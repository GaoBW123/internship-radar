package com.example.internshipradar.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.entity.JobPosting;
import com.example.internshipradar.mapper.JobPostingMapper;
import com.example.internshipradar.model.JobPage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class JobQueryService {

    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 100;

    private final JobPostingMapper jobPostingMapper;

    public JobPage query(String companyCode, String jobType, String city, String keyword,
                         String status, Long cursor, int size) {
        int pageSize = size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);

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
        // cursor 目前表示列表偏移量，前端只透传上一页返回的 nextCursor。
        long offset = cursor == null || cursor < 0 ? 0L : cursor;
        wrapper.last("ORDER BY COALESCE(publish_time, first_seen_at) DESC, id DESC LIMIT "
                + offset + ", " + (pageSize + 1));

        List<JobPosting> rows = jobPostingMapper.selectList(wrapper);
        boolean hasMore = rows.size() > pageSize;
        List<JobPosting> items = new ArrayList<>(hasMore ? rows.subList(0, pageSize) : rows);
        Long nextCursor = hasMore ? offset + pageSize : null;
        return new JobPage(items, nextCursor, hasMore);
    }
}
