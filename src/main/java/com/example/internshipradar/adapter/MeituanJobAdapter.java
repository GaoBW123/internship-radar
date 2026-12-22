package com.example.internshipradar.adapter;

import com.example.internshipradar.config.CrawlProperties;
import com.example.internshipradar.model.CrawlException;
import com.example.internshipradar.model.RawJobDTO;
import lombok.RequiredArgsConstructor;
import okhttp3.Request;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Component
@RequiredArgsConstructor
public class MeituanJobAdapter implements JobSiteAdapter {

    private static final ZoneId CHINA_ZONE = ZoneId.of("Asia/Shanghai");
    private static final Map<String, String> JOB_TYPE_TO_API = Map.of(
            "CAMPUS", "1",
            "INTERN", "2"
    );

    private final PublicApiHttp http;
    private final CrawlProperties props;

    @Override
    public String companyCode() {
        return "MEITUAN";
    }

    @Override
    public List<RawJobDTO> fetchJobs() {
        List<RawJobDTO> result = new ArrayList<>();
        List<String> configuredTypes = props.getMeituan().getJobTypes() == null
                ? List.of() : props.getMeituan().getJobTypes();
        for (String configured : configuredTypes) {
            String jobType = configured == null ? "" : configured.trim().toUpperCase(Locale.ROOT);
            String apiType = JOB_TYPE_TO_API.get(jobType);
            if (apiType == null) {
                throw new CrawlException("CONFIG_ERROR", "Unsupported Meituan jobType: " + configured, null);
            }
            fetchPages(result, jobType, apiType);
        }
        return result;
    }

    private void fetchPages(List<RawJobDTO> result, String jobType, String apiType) {
        int pageSize = Math.max(1, props.getMeituan().getPageSize());
        for (int pageNo = 1; pageNo <= props.getMaxPagesPerSite(); pageNo++) {
            JsonNode root = postPage(apiType, pageNo, pageSize);
            if (root.path("status").asInt(-1) != 1) {
                throw new CrawlException("API_ERROR",
                        "Meituan API error: " + http.text(root, "message"), null);
            }
            JsonNode data = root.path("data");
            JsonNode list = data.path("list");
            if (!list.isArray() || list.isEmpty()) {
                break;
            }
            for (JsonNode item : list) {
                String jobId = http.idText(item, "jobUnionId");
                if (jobId.isBlank()) {
                    continue;
                }
                String jobFamily = http.text(item, "jobFamily");
                String jobFamilyFilter = props.getMeituan().getJobFamilyFilter();
                if (jobFamilyFilter != null && !jobFamilyFilter.isBlank()
                        && !Objects.equals(jobFamilyFilter.trim(), jobFamily)) {
                    continue;
                }
                result.add(new RawJobDTO(
                        companyCode(),
                        jobId,
                        http.text(item, "name"),
                        joinNames(item.path("department")),
                        jobType,
                        firstNonBlank(http.text(item, "jobFamilyGroup"), http.text(item, "jobFamily")),
                        joinNames(item.path("cityList")),
                        http.text(item, "jobDuty"),
                        http.text(item, "jobRequirement"),
                        "https://zhaopin.meituan.com/web/position/detail?jobUnionId=" + jobId
                                + "&jobShareType=1&highlightType=campus",
                        parseEpochMillis(item.path("refreshTime"))
                ));
            }
            int totalPage = data.path("page").path("totalPage").asInt(0);
            if (pageNo >= totalPage) {
                break;
            }
            http.sleepQuietly(props.getRequestIntervalMs());
        }
    }

    private JsonNode postPage(String apiType, int pageNo, int pageSize) {
        Map<String, Object> page = new HashMap<>();
        page.put("pageNo", pageNo);
        page.put("pageSize", pageSize);
        Map<String, Object> jobType = new HashMap<>();
        jobType.put("code", apiType);
        jobType.put("subCode", List.of());
        Map<String, Object> payload = new HashMap<>();
        payload.put("page", page);
        payload.put("jobShareType", "1");
        payload.put("keywords", "");
        payload.put("cityList", List.of());
        payload.put("department", List.of());
        payload.put("jobType", List.of(jobType));
        Request request = new Request.Builder()
                .url(props.getMeituan().getListUrl())
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "https://zhaopin.meituan.com/web/campus")
                .header("Accept", "application/json, text/plain, */*")
                .post(http.jsonBody(payload, "Meituan"))
                .build();
        return http.executeJson(request, "Meituan");
    }

    private String joinNames(JsonNode array) {
        if (array == null || !array.isArray()) {
            return "";
        }
        List<String> values = new ArrayList<>();
        for (JsonNode item : array) {
            String name = item.path("name").asString("");
            if (!name.isBlank()) {
                values.add(name);
            }
        }
        return String.join("/", values);
    }

    private String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : (second == null ? "" : second);
    }

    private LocalDateTime parseEpochMillis(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        long millis = node.asLong(0);
        return millis <= 0 ? null : LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), CHINA_ZONE);
    }
}
