package com.example.internshipradar.adapter;

import com.example.internshipradar.config.CrawlProperties;
import com.example.internshipradar.model.CrawlException;
import com.example.internshipradar.model.RawJobDTO;
import lombok.RequiredArgsConstructor;
import okhttp3.Request;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class BilibiliJobAdapter implements JobSiteAdapter {

    private static final DateTimeFormatter PUSH_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final List<String> REQUIREMENT_MARKERS = List.of(
            "任职要求", "工作要求", "岗位要求", "职位要求", "任职资格");

    private final PublicApiHttp http;
    private final CrawlProperties props;

    @Override
    public String companyCode() {
        return "BILIBILI";
    }

    @Override
    public List<RawJobDTO> fetchJobs() {
        CsrfState csrf = new CsrfState(fetchCsrfToken());
        List<RawJobDTO> result = new ArrayList<>();
        List<String> configuredTypes = props.getBilibili().getPositionTypes();
        if (configuredTypes == null) {
            configuredTypes = List.of();
        }
        for (String configured : configuredTypes) {
            String jobType = configured == null ? "" : configured.trim().toUpperCase(Locale.ROOT);
            String apiType = switch (jobType) {
                case "INTERN" -> "0";
                case "CAMPUS" -> "3";
                default -> throw new CrawlException("CONFIG_ERROR",
                        "Unsupported Bilibili positionType: " + configured, null);
            };
            fetchPages(result, jobType, apiType, csrf);
        }
        return result;
    }

    private void fetchPages(List<RawJobDTO> result, String jobType, String apiType, CsrfState csrf) {
        int pageSize = Math.max(1, props.getBilibili().getPageSize());
        for (int pageNo = 1; pageNo <= props.getMaxPagesPerSite(); pageNo++) {
            JsonNode root = postPageWithCsrf(apiType, pageNo, pageSize, csrf);
            if (root.path("code").asInt(-1) != 0) {
                throw new CrawlException("API_ERROR",
                        "Bilibili API error: " + http.text(root, "message"), null);
            }
            JsonNode data = root.path("data");
            JsonNode list = data.path("list");
            if (!list.isArray() || list.isEmpty()) {
                break;
            }
            for (JsonNode item : list) {
                String jobId = http.idText(item, "id");
                if (jobId.isBlank()) {
                    continue;
                }
                String[] split = splitDescription(http.text(item, "positionDescription"));
                result.add(new RawJobDTO(
                        companyCode(),
                        jobId,
                        http.text(item, "positionName"),
                        "",
                        jobType,
                        http.text(item, "postCodeName"),
                        http.text(item, "workLocation"),
                        split[0],
                        split[1],
                        "https://jobs.bilibili.com/campus/positions/" + jobId
                                + "?type=" + apiType,
                        parsePushTime(http.text(item, "pushTime"))
                ));
            }
            int pages = data.path("pages").asInt(0);
            if (pages <= 0 || pageNo >= pages) {
                break;
            }
            http.sleepQuietly(props.getRequestIntervalMs());
        }
    }

    private JsonNode postPageWithCsrf(String apiType, int pageNo, int pageSize, CsrfState csrf) {
        for (int attempt = 0; attempt < 2; attempt++) {
            JsonNode root = postPage(apiType, pageNo, pageSize, csrf.token);
            if (root.path("code").asInt(-1) != -3) {
                return root;
            }
            csrf.token = fetchCsrfToken();
        }
        return postPage(apiType, pageNo, pageSize, csrf.token);
    }

    private JsonNode postPage(String apiType, int pageNo, int pageSize, String csrfToken) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("pageSize", pageSize);
        payload.put("pageNum", pageNo);
        payload.put("positionName", "");
        payload.put("workTypeList", List.of(apiType));
        payload.put("positionTypeList", List.of(apiType));
        payload.put("recruitType", null);
        payload.put("onlyHotRecruit", 0);
        List<String> postCodeList = props.getBilibili().getPostCodeList();
        if (postCodeList != null && !postCodeList.isEmpty()) {
            payload.put("postCodeList", postCodeList);
        }
        Request request = new Request.Builder()
                .url(props.getBilibili().getListUrl())
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Referer", "https://jobs.bilibili.com/campus/positions")
                .header("Accept", "application/json, text/plain, */*")
                .header("X-AppKey", "ops.ehr-api.auth")
                .header("X-UserType", "2")
                .header("X-CHANNEL", "campus")
                .header("X-CSRF", csrfToken)
                .post(http.jsonBody(payload, "Bilibili"))
                .build();
        return http.executeJson(request, "Bilibili");
    }

    private String fetchCsrfToken() {
        Request request = new Request.Builder()
                .url(props.getBilibili().getCsrfUrl())
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .header("Accept", "application/json, text/plain, */*")
                .header("X-AppKey", "ops.ehr-api.auth")
                .header("X-UserType", "2")
                .get()
                .build();
        JsonNode root = http.executeJson(request, "Bilibili CSRF");
        if (root.path("code").asInt(-1) != 0) {
            throw new CrawlException("API_ERROR",
                    "Bilibili CSRF error: " + http.text(root, "message"), null);
        }
        String token = http.text(root, "data");
        if (token.isBlank()) {
            throw new CrawlException("EMPTY_BODY", "Bilibili CSRF token is empty", null);
        }
        return token;
    }

    private String[] splitDescription(String raw) {
        if (raw == null || raw.isBlank()) {
            return new String[]{"", ""};
        }
        String text = raw.replaceAll("<[^>]+>", "\n")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">");
        int markerIndex = -1;
        for (String marker : REQUIREMENT_MARKERS) {
            int index = text.indexOf(marker);
            if (index >= 0 && (markerIndex < 0 || index < markerIndex)) {
                markerIndex = index;
            }
        }
        if (markerIndex < 0) {
            return new String[]{text.trim(), ""};
        }
        return new String[]{
                text.substring(0, markerIndex).trim(),
                text.substring(markerIndex).trim()
        };
    }

    private LocalDateTime parsePushTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(raw.trim(), PUSH_TIME_FORMAT);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static final class CsrfState {
        private String token;

        private CsrfState(String token) {
            this.token = token;
        }
    }
}
