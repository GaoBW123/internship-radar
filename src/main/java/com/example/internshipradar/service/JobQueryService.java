package com.example.internshipradar.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.entity.JobPosting;
import com.example.internshipradar.mapper.JobPostingMapper;
import com.example.internshipradar.model.ApiException;
import com.example.internshipradar.model.JobPage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class JobQueryService {

    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 100;
    private static final DateTimeFormatter CURSOR_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final JobPostingMapper jobPostingMapper;
    private final JobPageCacheService jobPageCacheService;

    public JobPage query(String companyCode, String jobType, String city, String keyword,
                         String status, String cursor, int size) {
        int pageSize = size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        String cacheKey = String.join("\u001F",
                normalizeCacheKey(companyCode, true),
                normalizeCacheKey(jobType, true),
                normalizeCacheKey(city, false),
                normalizeCacheKey(keyword, false),
                normalizeCacheKey(status, true),
                cursor == null ? "" : cursor.trim(),
                Integer.toString(pageSize));
        return jobPageCacheService.getOrLoad(cacheKey,
                () -> loadPage(companyCode, jobType, city, keyword, status, cursor, pageSize));
    }

    private JobPage loadPage(String companyCode, String jobType, String city, String keyword,
                             String status, String cursor, int pageSize) {
        LambdaQueryWrapper<JobPosting> wrapper = Wrappers.lambdaQuery(JobPosting.class);
        if (StringUtils.hasText(status) && !"ALL".equalsIgnoreCase(status.trim())) {
            wrapper.eq(JobPosting::getStatus, status.trim().toUpperCase(Locale.ROOT));
        }
        if (StringUtils.hasText(companyCode)) {
            wrapper.eq(JobPosting::getCompanyCode, companyCode.trim().toUpperCase(Locale.ROOT));
        }
        if (StringUtils.hasText(jobType)) {
            wrapper.eq(JobPosting::getJobType, jobType.trim().toUpperCase(Locale.ROOT));
        }
        if (StringUtils.hasText(city)) {
            wrapper.apply("JSON_CONTAINS(cities, JSON_QUOTE({0}))", city.trim());
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(JobPosting::getTitle, kw)
                    .or().like(JobPosting::getDepartment, kw)
                    .or().like(JobPosting::getCategory, kw));
        }
        // 用户端按官网发布 / 更新时间倒序，缺失时回退到首次发现时间。
        // cursor 是上一页最后一条的 (sort_time, id) keyset，前端只透传 nextCursor。
        CursorKey cursorKey = StringUtils.hasText(cursor) ? decodeCursor(cursor) : null;
        if (cursorKey != null) {
            // 显式拆成 OR 条件，让 MySQL 能用 (status, sort_time DESC, id DESC) 的 range 扫描。
            wrapper.and(w -> w.lt(JobPosting::getSortTime, cursorKey.sortTime())
                    .or(inner -> inner.eq(JobPosting::getSortTime, cursorKey.sortTime())
                            .lt(JobPosting::getId, cursorKey.jobId())));
        }
        wrapper.orderByDesc(JobPosting::getSortTime)
                .orderByDesc(JobPosting::getId)
                .last("LIMIT " + (pageSize + 1));

        List<JobPosting> rows = jobPostingMapper.selectList(wrapper);
        boolean hasMore = rows.size() > pageSize;
        List<JobPosting> items = new ArrayList<>(hasMore ? rows.subList(0, pageSize) : rows);
        String nextCursor = null;
        if (hasMore) {
            JobPosting last = items.get(items.size() - 1);
            LocalDateTime sortTime = last.getSortTime() != null
                    ? last.getSortTime()
                    : (last.getPublishTime() != null ? last.getPublishTime() : last.getFirstSeenAt());
            nextCursor = encodeCursor(sortTime, last.getId());
        }
        return new JobPage(items, nextCursor, hasMore);
    }

    private String normalizeCacheKey(String value, boolean upperCase) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String trimmed = value.trim();
        return upperCase ? trimmed.toUpperCase(Locale.ROOT) : trimmed;
    }

    private String encodeCursor(LocalDateTime sortTime, Long jobId) {
        String raw = sortTime.format(CURSOR_TIME_FORMAT) + "|" + jobId;
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private CursorKey decodeCursor(String cursor) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("cursor format");
            }
            return new CursorKey(LocalDateTime.parse(parts[0], CURSOR_TIME_FORMAT), Long.parseLong(parts[1]));
        } catch (IllegalArgumentException | DateTimeParseException exception) {
            throw ApiException.badRequest("cursor 参数无效");
        }
    }

    private record CursorKey(LocalDateTime sortTime, Long jobId) {
    }
}
