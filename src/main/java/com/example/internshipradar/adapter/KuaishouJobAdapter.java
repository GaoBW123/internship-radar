package com.example.internshipradar.adapter;

import com.example.internshipradar.config.CrawlProperties;
import com.example.internshipradar.model.CrawlException;
import com.example.internshipradar.model.RawJobDTO;
import lombok.RequiredArgsConstructor;
import okhttp3.HttpUrl;
import okhttp3.Request;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class KuaishouJobAdapter implements JobSiteAdapter {

    private static final ZoneId CHINA_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Map<String, String> CATEGORY_NAMES = Map.ofEntries(
            Map.entry("gamePlanning", "游戏类"),
            Map.entry("PM", "项目管理类"),
            Map.entry("tech", "技术类"),
            Map.entry("sales", "销售类"),
            Map.entry("algorithm", "算法类"),
            Map.entry("engeering", "工程类"),
            Map.entry("production", "产品类"),
            Map.entry("operation", "运营类"),
            Map.entry("marketing", "市场类"),
            Map.entry("design", "设计类"),
            Map.entry("function", "职能类"),
            Map.entry("strategysupport", "战略支持类"),
            Map.entry("analysis", "战略分析类"),
            Map.entry("other", "其他")
    );

    private final PublicApiHttp http;
    private final CrawlProperties props;

    @Override
    public String companyCode() {
        return "KUAISHOU";
    }

    @Override
    public boolean enabled() {
        return props.getKuaishou().isEnabled();
    }

    @Override
    public String disabledReason() {
        return "campus.kuaishou.cn/robots.txt 当前为 Disallow: /；默认关闭，确认站点授权后再启用";
    }

    @Override
    public List<RawJobDTO> fetchJobs() {
        if (!enabled()) {
            throw new CrawlException("SOURCE_DISABLED",
                    "快手表单源默认关闭：campus.kuaishou.cn/robots.txt 当前为 Disallow: /，请确认站点授权后再设置 radar.crawl.kuaishou.enabled=true",
                    null);
        }
        ProjectSelection projects = discoverCurrentProjects();
        List<RawJobDTO> result = new ArrayList<>();
        List<String> configuredTypes = props.getKuaishou().getPositionTypes() == null
                ? List.of() : props.getKuaishou().getPositionTypes();
        for (String configured : configuredTypes) {
            String jobType = configured == null ? "" : configured.trim().toUpperCase(Locale.ROOT);
            String nature = switch (jobType) {
                case "INTERN" -> "intern";
                case "CAMPUS" -> "fulltime";
                default -> throw new CrawlException("CONFIG_ERROR",
                        "Unsupported Kuaishou positionType: " + configured, null);
            };
            List<String> codes = projects.codesFor(nature);
            if (!codes.isEmpty()) {
                fetchProjectPages(result, jobType, nature, codes);
            }
        }
        return result;
    }

    private ProjectSelection discoverCurrentProjects() {
        String url = props.getKuaishou().getProjectListUrl();
        HttpUrl parsed = HttpUrl.parse(url);
        if (parsed == null) {
            throw new CrawlException("CONFIG_ERROR", "Invalid Kuaishou project list URL", null);
        }
        HttpUrl requestUrl = parsed.newBuilder()
                .addQueryParameter("pageNum", "1")
                .addQueryParameter("pageSize", "100")
                .build();
        Request request = new Request.Builder()
                .url(requestUrl)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Accept", "application/json, text/plain, */*")
                .get()
                .build();
        JsonNode root = http.executeJson(request, "Kuaishou projects");
        if (root.path("code").asInt(-1) != 0) {
            throw new CrawlException("API_ERROR",
                    "Kuaishou project list error: " + http.text(root, "message"), null);
        }
        JsonNode list = root.path("result").path("list");
        if (!list.isArray()) {
            throw new CrawlException("CONFIG_ERROR", "Kuaishou project list missing", null);
        }
        Map<String, Integer> maxYear = new LinkedHashMap<>();
        for (JsonNode item : list) {
            String projectType = http.text(item, "projectType");
            int year = parseInt(http.text(item, "year"), 0);
            maxYear.merge(projectType, year, Math::max);
        }
        Map<String, List<String>> selected = new LinkedHashMap<>();
        for (JsonNode item : list) {
            String code = http.text(item, "code");
            String projectType = http.text(item, "projectType");
            int year = parseInt(http.text(item, "year"), 0);
            if (code.isBlank() || !maxYear.containsKey(projectType) || year != maxYear.get(projectType)) {
                continue;
            }
            selected.computeIfAbsent(projectType, key -> new ArrayList<>()).add(code);
        }
        return new ProjectSelection(selected);
    }

    private void fetchProjectPages(List<RawJobDTO> result, String jobType, String nature,
                                   List<String> projectCodes) {
        int pageSize = Math.max(1, props.getKuaishou().getPageSize());
        for (int pageNum = 1; pageNum <= props.getMaxPagesPerSite(); pageNum++) {
            JsonNode root = postPage(nature, projectCodes, pageNum, pageSize);
            if (root.path("code").asInt(-1) != 0) {
                throw new CrawlException("API_ERROR",
                        "Kuaishou API error: " + http.text(root, "message"), null);
            }
            JsonNode data = root.path("result");
            JsonNode list = data.path("list");
            if (!list.isArray() || list.isEmpty()) {
                break;
            }
            for (JsonNode item : list) {
                String jobId = http.idText(item, "id");
                if (jobId.isBlank()) {
                    continue;
                }
                String code = http.text(item, "code");
                String projectCode = http.text(item, "recruitSubProjectCode");
                result.add(new RawJobDTO(
                        companyCode(),
                        jobId,
                        http.text(item, "name"),
                        http.text(item, "departmentName"),
                        jobType,
                        categoryName(http.text(item, "positionCategoryCode")),
                        joinWorkLocations(item.path("workLocationDicts")),
                        http.text(item, "description"),
                        http.text(item, "positionDemand"),
                        "https://campus.kuaishou.cn/recruit/campus/e/#/campus/job-info/" + jobId
                                + "?code=" + code + "&recruitSubProjectCodes=" + projectCode,
                        parsePublishTime(item)
                ));
            }
            int pages = data.path("pages").asInt(0);
            if (pages > 0) {
                if (pageNum >= pages) {
                    break;
                }
            } else if (!data.path("hasNextPage").asBoolean(false)) {
                break;
            }
            http.sleepQuietly(props.getRequestIntervalMs());
        }
    }

    private JsonNode postPage(String nature, List<String> projectCodes, int pageNum, int pageSize) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("pageNum", pageNum);
        payload.put("pageSize", pageSize);
        payload.put("positionNatureCode", nature);
        payload.put("recruitSubProjectCodes", projectCodes);
        List<String> categories = props.getKuaishou().getPositionCategoryCodes();
        if (categories != null && !categories.isEmpty()) {
            payload.put("positionCategoryCodes", categories);
        }
        Request request = new Request.Builder()
                .url(props.getKuaishou().getListUrl())
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "https://campus.kuaishou.cn/recruit/campus/e/")
                .header("Accept", "application/json, text/plain, */*")
                .post(http.jsonBody(payload, "Kuaishou"))
                .build();
        return http.executeJson(request, "Kuaishou");
    }

    private String joinWorkLocations(JsonNode array) {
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

    private String categoryName(String code) {
        return CATEGORY_NAMES.getOrDefault(code, code);
    }

    private LocalDateTime parsePublishTime(JsonNode item) {
        String releaseTime = http.text(item, "releaseTime");
        if (!releaseTime.isBlank()) {
            try {
                return LocalDateTime.parse(releaseTime.trim(), DATE_TIME_FORMAT);
            } catch (Exception ignored) {
                // fall back to updateTime
            }
        }
        JsonNode updateTime = item.path("updateTime");
        long millis = updateTime.asLong(0);
        return millis <= 0 ? null : LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), CHINA_ZONE);
    }

    private int parseInt(String raw, int fallback) {
        try {
            return Integer.parseInt(raw);
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private record ProjectSelection(Map<String, List<String>> codesByType) {
        private List<String> codesFor(String nature) {
            return codesByType.getOrDefault(nature, List.of());
        }
    }
}
