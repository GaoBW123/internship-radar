package com.example.internshipradar.adapter;

import com.example.internshipradar.config.CrawlProperties;
import com.example.internshipradar.model.CrawlException;
import com.example.internshipradar.model.RawJobDTO;
import lombok.RequiredArgsConstructor;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class NeteaseJobAdapter implements JobSiteAdapter {

    private static final int CAMPUS_PAGE_SIZE = 50;
    private static final int HR_PAGE_SIZE = 100;
    private static final String HR_EXTERNAL_ID_PREFIX = "HR:";
    private static final String HR_DETAIL_URL_PREFIX = "https://hr.163.com/job-detail.html?id=";
    private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");
    private static final ZoneId CHINA_ZONE = ZoneId.of("Asia/Shanghai");

    private final OkHttpClient okHttpClient;
    private final ObjectMapper objectMapper;
    private final CrawlProperties props;

    @Override
    public String companyCode() { return "NETEASE"; }

    @Override
    public List<RawJobDTO> fetchJobs() {
        List<RawJobDTO> result = new ArrayList<>();
        fetchCampusJobs(result);
        if (props.getNetease().isHrEnabled()) {
            fetchHrInternJobs(result);
        }
        return result;
    }

    private void fetchCampusJobs(List<RawJobDTO> result) {
        for (Map.Entry<String, String> entry : props.getNetease().getProjectIds().entrySet()) {
            String jobType = entry.getKey().trim().toUpperCase(Locale.ROOT);
            String projectId = entry.getValue();
            if (projectId == null || projectId.isBlank()) continue;

            // 官网校招职位类别：1=技术，2=人工智能；接口单次只能传一个类别
            List<String> positionTypes = normalizeCodes(props.getNetease().getCampusPositionTypes());
            if (positionTypes.isEmpty()) {
                fetchCampusPages(result, jobType, projectId.trim(), null);
            } else {
                for (String positionType : positionTypes) {
                    fetchCampusPages(result, jobType, projectId.trim(), positionType);
                }
            }
        }
    }

    private void fetchCampusPages(List<RawJobDTO> result, String jobType,
                                  String projectId, String positionType) {
        for (int page = 1; page <= props.getMaxPagesPerSite(); page++) {
            JsonNode root = getCampusPage(projectId, positionType, page);
            checkApiCode(root, "Netease campus");
            JsonNode dataNode = root.path("data");
            JsonNode listNode = dataNode.path("list");
            if (!listNode.isArray() || listNode.isEmpty()) {
                break;
            }

            for (JsonNode item : listNode) {
                String posId = text(item, "id");
                if (posId.isEmpty()) continue;

                result.add(new RawJobDTO(
                        companyCode(),
                        posId,
                        textOf(item, "positionName", "name"),
                        textOf(item, "firstDepName", "deptName"),
                        jobType,
                        textOf(item, "positionTypeName", "categoryName"),
                        textOf(item, "workPlaceName", "workPlaceNameList", "workPlace"),
                        textOf(item, "positionDescription", "description"),
                        textOf(item, "positionRequirement", "requirement"),
                        "https://campus.163.com/app/detail/index?id=" + posId + "&projectId=" + projectId,
                        parseEpochMillis(item.path("updateTime"))
                ));
            }

            int total = dataNode.path("total").asInt(0);
            if (page * CAMPUS_PAGE_SIZE >= total) {
                break;
            }
            sleepQuietly(props.getRequestIntervalMs());
        }
    }

    private void fetchHrInternJobs(List<RawJobDTO> result) {
        int workType = props.getNetease().getHrWorkType();
        // 网易实习接口支持逗号分隔多个 postType 编码；01=技术，03=游戏程序，05=游戏测试，07=人工智能
        String postTypeFilter = String.join(",", normalizeCodes(props.getNetease().getHrPostTypes()));
        for (int page = 1; page <= props.getMaxPagesPerSite(); page++) {
            JsonNode root = postHrPage(workType, postTypeFilter, page);
            checkApiCode(root, "Netease HR");
            JsonNode dataNode = root.path("data");
            JsonNode listNode = dataNode.path("list");
            if (!listNode.isArray() || listNode.isEmpty()) {
                break;
            }

            for (JsonNode item : listNode) {
                String posId = text(item, "id");
                if (posId.isEmpty()) continue;

                result.add(new RawJobDTO(
                        companyCode(),
                        HR_EXTERNAL_ID_PREFIX + posId,
                        text(item, "name"),
                        textOf(item, "firstDepName", "deptName"),
                        "INTERN",
                        textOf(item, "firstPostTypeName", "positionTypeName", "categoryName"),
                        textOf(item, "workPlaceNameList", "workPlaceName", "workPlace"),
                        textOf(item, "description", "positionDescription"),
                        textOf(item, "requirement", "positionRequirement"),
                        HR_DETAIL_URL_PREFIX + posId,
                        parseEpochMillis(item.path("updateTime"))
                ));
            }

            int total = dataNode.path("total").asInt(0);
            if (page * HR_PAGE_SIZE >= total) {
                break;
            }
            sleepQuietly(props.getRequestIntervalMs());
        }
    }

    private JsonNode getCampusPage(String projectId, String positionType, int currentPage) {
        String listUrl = props.getNetease().getListUrl();
        HttpUrl baseUrl = HttpUrl.parse(listUrl);
        if (baseUrl == null) {
            throw new CrawlException("CONFIG_ERROR", "Invalid Netease list URL: " + listUrl, null);
        }
        HttpUrl.Builder urlBuilder = baseUrl.newBuilder()
                .addQueryParameter("projectId", projectId)
                .addQueryParameter("currentPage", String.valueOf(currentPage))
                .addQueryParameter("pageSize", String.valueOf(CAMPUS_PAGE_SIZE));
        if (positionType != null && !positionType.isBlank()) {
            urlBuilder.addQueryParameter("positionType", positionType);
        }
        HttpUrl url = urlBuilder.build();

        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "https://campus.163.com/app/job/position?id=" + projectId)
                .header("Accept", "application/json, text/plain, */*")
                .get()
                .build();
        return executeJson(request, "Netease campus");
    }

    private JsonNode postHrPage(int workType, String postTypeFilter, int currentPage) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("currentPage", currentPage);
        payload.put("pageSize", HR_PAGE_SIZE);
        payload.put("workType", workType);
        if (postTypeFilter != null && !postTypeFilter.isBlank()) {
            payload.put("postType", postTypeFilter);
        }

        RequestBody body;
        try {
            body = RequestBody.create(objectMapper.writeValueAsString(payload), JSON_MEDIA);
        } catch (JacksonException e) {
            throw new CrawlException("PARSE_ERROR", "Netease HR request body serialize failed", e);
        }

        Request request = new Request.Builder()
                .url(props.getNetease().getHrListUrl())
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "https://hr.163.com/job-list.html?workType=" + workType)
                .header("Origin", "https://hr.163.com")
                .header("Accept", "application/json, text/plain, */*")
                .post(body)
                .build();
        return executeJson(request, "Netease HR");
    }

    private List<String> normalizeCodes(List<String> configured) {
        if (configured == null) return List.of();
        return configured.stream()
                .filter(item -> item != null && !item.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    private void checkApiCode(JsonNode root, String label) {
        int code = root.path("code").asInt(-1);
        if (code != 200) {
            throw new CrawlException("API_ERROR",
                    label + " API error: code=" + code + " msg=" + text(root, "msg"), null);
        }
    }

    private JsonNode executeJson(Request request, String label) {
        try (Response resp = okHttpClient.newCall(request).execute()) {
            if (!resp.isSuccessful()) {
                throw new CrawlException("HTTP_" + resp.code(), label + " HTTP error: " + resp.code(), null);
            }
            String respStr = resp.body() != null ? resp.body().string() : "";
            if (respStr.isBlank()) {
                throw new CrawlException("EMPTY_BODY", label + " returned empty body", null);
            }
            return objectMapper.readTree(respStr);
        } catch (SocketTimeoutException e) {
            throw new CrawlException("TIMEOUT", label + " timeout", e);
        } catch (JacksonException e) {
            throw new CrawlException("PARSE_ERROR", label + " JSON parse failed", e);
        } catch (IOException e) {
            throw new CrawlException("NETWORK_ERROR", label + " IO error", e);
        }
    }

    private LocalDateTime parseEpochMillis(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return null;
        long millis = node.asLong(0);
        if (millis <= 0) return null;
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), CHINA_ZONE);
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "" : value.asString("");
    }

    private String textOf(JsonNode node, String... keys) {
        for (String key : keys) {
            JsonNode child = node.path(key);
            if (child.isArray()) {
                List<String> items = new ArrayList<>();
                child.forEach(c -> items.add(c.asString("")));
                if (!items.isEmpty()) return String.join(",", items);
            } else if (!child.isMissingNode() && !child.isNull() && !child.asString("").isBlank()) {
                return child.asString("");
            }
        }
        return "";
    }

    private void sleepQuietly(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
