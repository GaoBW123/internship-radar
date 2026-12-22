package com.example.internshipradar.adapter;

import com.example.internshipradar.config.CrawlProperties;
import com.example.internshipradar.model.CrawlException;
import com.example.internshipradar.model.RawJobDTO;
import lombok.RequiredArgsConstructor;
import okhttp3.FormBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class BaiduJobAdapter implements JobSiteAdapter {

    /** 百度列表接口单页上限为 20，超过会返回 Illegal argument : pageSize */
    private static final int PAGE_SIZE = 20;

    /** 业务招聘类型 -> 百度接口 recruitType 枚举 */
    private static final Map<String, String> RECRUIT_TYPE_MAPPING = Map.of(
            "INTERN", "INTERN",
            "CAMPUS", "GRADUATE"
    );

    private final OkHttpClient okHttpClient;
    private final ObjectMapper objectMapper;
    private final CrawlProperties props;

    @Override
    public String companyCode() { return "BAIDU"; }

    @Override
    public List<RawJobDTO> fetchJobs() {
        List<RawJobDTO> result = new ArrayList<>();

        for (String jobType : props.getBaidu().getRecruitTypes()) {
            String normalizedJobType = jobType == null ? "" : jobType.trim().toUpperCase(Locale.ROOT);
            String recruitTypeCode = RECRUIT_TYPE_MAPPING.get(normalizedJobType);
            if (recruitTypeCode == null) {
                throw new CrawlException("CONFIG_ERROR", "Unsupported Baidu recruitType: " + jobType, null);
            }

            // 官网职位类别筛选：postType=1 为技术类，减少抓取后再过滤的成本
            List<String> postTypes = normalizePostTypes(props.getBaidu().getPostTypes());
            if (postTypes.isEmpty()) {
                fetchPagesForPostType(result, normalizedJobType, recruitTypeCode, null);
            } else {
                for (String postType : postTypes) {
                    fetchPagesForPostType(result, normalizedJobType, recruitTypeCode, postType);
                }
            }
        }
        return result;
    }

    private void fetchPagesForPostType(List<RawJobDTO> result, String jobType,
                                       String recruitTypeCode, String postTypeCode) {
        for (int page = 1; page <= props.getMaxPagesPerSite(); page++) {
            JsonNode root = postPage(recruitTypeCode, postTypeCode, page);
            String apiStatus = text(root, "status");
            if (!"ok".equalsIgnoreCase(apiStatus)) {
                throw new CrawlException("API_ERROR",
                        "Baidu API error: " + text(root, "message"), null);
            }

            JsonNode dataNode = root.path("data");
            JsonNode listNode = dataNode.path("list");
            if (!listNode.isArray() || listNode.isEmpty()) {
                break;
            }

            for (JsonNode item : listNode) {
                String postId = text(item, "postId");
                if (postId.isEmpty()) continue;

                String department = text(item, "orgName");
                if (department.isBlank()) {
                    department = text(item, "bgShortName");
                }

                result.add(new RawJobDTO(
                        companyCode(),
                        postId,
                        text(item, "name"),
                        department,
                        jobType,
                        text(item, "postType"),
                        text(item, "workPlace"),
                        text(item, "workContent"),
                        text(item, "serviceCondition"),
                        "https://talent.baidu.com/jobs/detail/" + recruitTypeCode + "/" + postId,
                        parseDateTime(text(item, "publishDate"))
                ));
            }

            int total = parseInt(dataNode.path("total").asString("0"), 0);
            if (page * PAGE_SIZE >= total) {
                break;
            }
            sleepQuietly(props.getRequestIntervalMs());
        }
    }

    private List<String> normalizePostTypes(List<String> configured) {
        if (configured == null) return List.of();
        return configured.stream()
                .filter(item -> item != null && !item.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
    }

    private JsonNode postPage(String recruitType, String postType, int curPage) {
        FormBody.Builder formBuilder = new FormBody.Builder()
                .add("recruitType", recruitType)
                .add("pageSize", String.valueOf(PAGE_SIZE))
                .add("curPage", String.valueOf(curPage))
                .add("keyWord", "");
        if (postType != null && !postType.isBlank()) {
            formBuilder.add("postType", postType);
        }
        FormBody form = formBuilder.build();

        Request request = new Request.Builder()
                .url(props.getBaidu().getListUrl())
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "https://talent.baidu.com/jobs/list")
                .header("Accept", "application/json, text/plain, */*")
                .post(form)
                .build();

        return executeJson(request);
    }

    private JsonNode executeJson(Request request) {
        try (Response resp = okHttpClient.newCall(request).execute()) {
            if (!resp.isSuccessful()) {
                throw new CrawlException("HTTP_" + resp.code(), "Baidu HTTP error: " + resp.code(), null);
            }
            String body = resp.body() != null ? resp.body().string() : "";
            if (body.isBlank()) {
                throw new CrawlException("EMPTY_BODY", "Baidu returned empty body", null);
            }
            return objectMapper.readTree(body);
        } catch (SocketTimeoutException e) {
            throw new CrawlException("TIMEOUT", "Baidu request timeout", e);
        } catch (JacksonException e) {
            throw new CrawlException("PARSE_ERROR", "Baidu JSON parse failed", e);
        } catch (IOException e) {
            throw new CrawlException("NETWORK_ERROR", "Baidu IO error", e);
        }
    }

    private LocalDateTime parseDateTime(String raw) {
        if (raw == null || raw.length() < 10) return null;
        try {
            return LocalDate.parse(raw.substring(0, 10)).atStartOfDay();
        } catch (Exception ignored) {
            return null;
        }
    }

    private int parseInt(String raw, int defaultValue) {
        try {
            return Integer.parseInt(raw);
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "" : value.asString("");
    }

    private void sleepQuietly(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
}
