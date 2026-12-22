package com.example.internshipradar.adapter;

import com.example.internshipradar.config.CrawlProperties;
import com.example.internshipradar.model.CrawlException;
import com.example.internshipradar.model.RawJobDTO;
import lombok.RequiredArgsConstructor;
import okhttp3.Request;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class XiaohongshuJobAdapter implements JobSiteAdapter {

    private final PublicApiHttp http;
    private final CrawlProperties props;

    @Override
    public String companyCode() {
        return "XIAOHONGSHU";
    }

    @Override
    public List<RawJobDTO> fetchJobs() {
        List<String> configuredTypes = props.getXiaohongshu().getPositionTypes();
        if (configuredTypes == null) {
            configuredTypes = List.of();
        }
        List<String> types = configuredTypes.stream()
                .filter(item -> item != null && !item.isBlank())
                .map(item -> item.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
        Map<String, RawJobDTO> jobs = new LinkedHashMap<>();
        // 先加载 intern 池，再加载 campus 池；campus 池同时包含校招和实习，按 positionId 去重
        fetchPool("intern", jobs);
        fetchPool("campus", jobs);
        return jobs.values().stream()
                .filter(job -> types.contains(job.jobType()))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    private void fetchPool(String pool, Map<String, RawJobDTO> jobs) {
        int pageSize = Math.max(1, props.getXiaohongshu().getPageSize());
        for (int pageNum = 1; pageNum <= props.getMaxPagesPerSite(); pageNum++) {
            JsonNode root = postPage(pool, pageNum, pageSize);
            if (root.path("statusCode").asInt(-1) != 200) {
                throw new CrawlException("API_ERROR",
                        "Xiaohongshu API error: " + http.text(root, "errorMsg"), null);
            }
            JsonNode data = root.path("data");
            JsonNode list = data.path("list");
            if (!list.isArray() || list.isEmpty()) {
                break;
            }
            for (JsonNode item : list) {
                String jobId = http.idText(item, "positionId");
                if (jobId.isBlank() || jobs.containsKey(jobId)) {
                    continue;
                }
                String projectName = http.text(item, "jobProjectName");
                String title = http.text(item, "positionName");
                String jobType = classifyJobType(pool, projectName, title);
                RawJobDTO dto = new RawJobDTO(
                        companyCode(),
                        jobId,
                        title,
                        "",
                        jobType,
                        category(item),
                        http.text(item, "workplace"),
                        http.text(item, "duty"),
                        http.text(item, "qualification"),
                        detailUrl(pool, jobId),
                        parsePublishTime(http.text(item, "publishTime"))
                );
                jobs.put(jobId, dto);
            }
            int totalPage = data.path("totalPage").asInt(0);
            if (totalPage <= 0 || pageNum >= totalPage) {
                break;
            }
            http.sleepQuietly(props.getRequestIntervalMs());
        }
    }

    private JsonNode postPage(String pool, int pageNum, int pageSize) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("recruitType", pool);
        payload.put("pageNum", pageNum);
        payload.put("pageSize", pageSize);
        payload.put("positionName", "");
        String jobTypeFilter = props.getXiaohongshu().getJobTypeFilter();
        if (jobTypeFilter != null && !jobTypeFilter.isBlank()) {
            payload.put("jobType", jobTypeFilter.trim());
        }
        Request request = new Request.Builder()
                .url(props.getXiaohongshu().getListUrl())
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "https://job.xiaohongshu.com/campus/position")
                .header("Accept", "application/json, text/plain, */*")
                .post(http.jsonBody(payload, "Xiaohongshu"))
                .build();
        return http.executeJson(request, "Xiaohongshu");
    }

    private String classifyJobType(String pool, String projectName, String title) {
        if ("intern".equals(pool)) {
            return "INTERN";
        }
        String text = (projectName == null ? "" : projectName) + " " + (title == null ? "" : title);
        return text.contains("实习") ? "INTERN" : "CAMPUS";
    }

    private String category(JsonNode item) {
        String direction = http.text(item, "directionName");
        String jobType = http.text(item, "jobType");
        if (direction.isBlank()) {
            return jobType;
        }
        return jobType.isBlank() ? direction : direction + " / " + jobType;
    }

    private String detailUrl(String pool, String jobId) {
        return "intern".equals(pool)
                ? "https://job.xiaohongshu.com/campus/intern/position/" + jobId
                : "https://job.xiaohongshu.com/campus/position/" + jobId;
    }

    private LocalDateTime parsePublishTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim()).atStartOfDay();
        } catch (Exception exception) {
            return null;
        }
    }
}
