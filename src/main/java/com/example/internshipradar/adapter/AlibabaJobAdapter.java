package com.example.internshipradar.adapter;

import com.example.internshipradar.config.CrawlProperties;
import com.example.internshipradar.model.CrawlException;
import com.example.internshipradar.model.RawJobDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class AlibabaJobAdapter implements JobSiteAdapter {

    private static final ZoneId CHINA_ZONE = ZoneId.of("Asia/Shanghai");
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36";
    private static final Pattern YEAR_PATTERN = Pattern.compile("(20\\d{2})");
    private static final List<String> KNOWN_SECTIONS = List.of("graduate", "internship", "topTalentPlan");

    private final PublicApiHttp http;
    private final OkHttpClient okHttpClient;
    private final CrawlProperties props;

    @Override
    public String companyCode() {
        return "ALIBABA";
    }

    @Override
    public List<RawJobDTO> fetchJobs() {
        String csrfToken = fetchCsrfToken();
        List<Batch> batches = discoverBatches(csrfToken);
        List<RawJobDTO> result = new ArrayList<>();
        for (Batch batch : batches) {
            fetchBatchPages(result, batch, csrfToken);
        }
        return result;
    }

    private void fetchBatchPages(List<RawJobDTO> result, Batch batch, String csrfToken) {
        int pageSize = Math.max(1, props.getAlibaba().getPageSize());
        int maxPages = props.getMaxPagesPerSite();
        for (int pageIndex = 1; pageIndex <= maxPages; pageIndex++) {
            JsonNode root = postJson(
                    props.getAlibaba().getSearchUrl(),
                    searchPayload(batch.id, pageIndex, pageSize),
                    csrfToken,
                    "Alibaba search"
            );
            if (!root.path("success").asBoolean(false)) {
                throw new CrawlException("API_ERROR",
                        "Alibaba search error: " + http.text(root, "errorMsg"), null);
            }
            JsonNode content = root.path("content");
            JsonNode datas = content.path("datas");
            if (!datas.isArray() || datas.isEmpty()) {
                break;
            }
            for (JsonNode item : datas) {
                String jobId = http.idText(item, "id");
                if (jobId.isBlank()) {
                    continue;
                }
                result.add(new RawJobDTO(
                        companyCode(),
                        jobId,
                        http.text(item, "name"),
                        joinTextArray(item.path("circleNames")),
                        batch.jobType,
                        http.text(item, "categoryName"),
                        joinTextArray(item.path("workLocations")),
                        http.text(item, "description"),
                        http.text(item, "requirement"),
                        "https://campus-talent.alibaba.com/campus/position/" + jobId,
                        parseEpochMillis(item.path("modifyTime"))
                ));
            }
            int totalCount = content.path("totalCount").asInt(0);
            int pages = (totalCount + pageSize - 1) / pageSize;
            if (pageIndex >= pages) {
                break;
            }
            http.sleepQuietly(props.getRequestIntervalMs());
        }
    }

    private List<Batch> discoverBatches(String csrfToken) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("channel", props.getAlibaba().getChannel());
        payload.put("language", props.getAlibaba().getLanguage());
        JsonNode root = postJson(props.getAlibaba().getBatchUrl(), payload, csrfToken, "Alibaba batches");
        if (!root.path("success").asBoolean(false)) {
            throw new CrawlException("API_ERROR",
                    "Alibaba batch error: " + http.text(root, "errorMsg"), null);
        }
        JsonNode content = root.path("content");
        List<Batch> candidates = new ArrayList<>();
        addBatches(content.path("graduate"), "CAMPUS", candidates);
        addBatches(content.path("internship"), "INTERN", candidates);
        addBatches(content.path("topTalentPlan"), "CAMPUS", candidates);
        for (JsonNode sectionNode : content.path("sequence")) {
            if (!sectionNode.isString()) {
                continue;
            }
            String section = sectionNode.asString("");
            if (KNOWN_SECTIONS.contains(section)) {
                continue;
            }
            String inferredType = section.toLowerCase().contains("intern") ? "INTERN" : "CAMPUS";
            addBatches(content.path(section), inferredType, candidates);
        }
        List<Batch> batches = selectCurrentBatches(candidates);
        if (batches.isEmpty()) {
            throw new CrawlException("CONFIG_ERROR", "Alibaba current batches are empty", null);
        }
        log.info("Alibaba discovered batches: {}", batches);
        return batches;
    }

    private void addBatches(JsonNode array, String jobType, List<Batch> batches) {
        if (!array.isArray()) {
            return;
        }
        for (JsonNode item : array) {
            long id = item.path("id").asLong(0);
            if (id <= 0) {
                continue;
            }
            String name = item.path("name").asString("");
            Batch batch = new Batch(id, jobType, name, extractYear(item));
            if (batches.stream().noneMatch(existing -> existing.id == id)) {
                batches.add(batch);
            }
        }
    }

    private List<Batch> selectCurrentBatches(List<Batch> candidates) {
        Map<Long, Batch> result = new LinkedHashMap<>();
        selectForGroup(candidates.stream().filter(b -> "CAMPUS".equals(b.jobType)).toList(), true)
                .forEach(b -> result.putIfAbsent(b.id, b));
        selectForGroup(candidates.stream().filter(b -> "INTERN".equals(b.jobType)).toList(), false)
                .forEach(b -> result.putIfAbsent(b.id, b));
        return new ArrayList<>(result.values());
    }

    private List<Batch> selectForGroup(List<Batch> group, boolean dropYearlessWhenYearPresent) {
        if (group.isEmpty()) {
            return List.of();
        }
        List<Integer> years = group.stream()
                .map(Batch::year)
                .filter(year -> year != null)
                .toList();
        if (years.isEmpty()) {
            return group;
        }
        int maxYear = years.stream().max(Comparator.naturalOrder()).orElseThrow();
        if (!dropYearlessWhenYearPresent) {
            // 实习生批次中日常/研究型项目没有年份，必须保留
            return group.stream()
                    .filter(batch -> batch.year == null || batch.year == maxYear)
                    .toList();
        }
        return group.stream()
                .filter(batch -> batch.year != null && batch.year == maxYear)
                .toList();
    }

    private Integer extractYear(JsonNode item) {
        String text = item.path("name").asString("") + " "
                + item.path("enName").asString("") + " "
                + item.path("remark").asString("");
        Matcher matcher = YEAR_PATTERN.matcher(text);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : null;
    }

    private Map<String, Object> searchPayload(long batchId, int pageIndex, int pageSize) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("batchId", batchId);
        payload.put("pageIndex", pageIndex);
        payload.put("pageSize", pageSize);
        payload.put("channel", props.getAlibaba().getChannel());
        payload.put("language", props.getAlibaba().getLanguage());
        String subCategories = props.getAlibaba().getSubCategories();
        if (subCategories != null && !subCategories.isBlank()) {
            payload.put("subCategories", subCategories.trim());
        }
        return payload;
    }

    private JsonNode postJson(String url, Object payload, String csrfToken, String label) {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", props.getAlibaba().getCsrfUrl())
                .header("Origin", "https://campus-talent.alibaba.com")
                .header("Accept", "application/json, text/plain, */*")
                .header("Cookie", "XSRF-TOKEN=" + csrfToken)
                .header("X-XSRF-TOKEN", csrfToken)
                .post(http.jsonBody(payload, label))
                .build();
        return http.executeJson(request, label);
    }

    private String fetchCsrfToken() {
        Request request = new Request.Builder()
                .url(props.getAlibaba().getCsrfUrl())
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .get()
                .build();
        try (Response response = okHttpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new CrawlException("HTTP_" + response.code(),
                        "Alibaba CSRF HTTP error: " + response.code(), null);
            }
            for (String header : response.headers("Set-Cookie")) {
                if (header.regionMatches(true, 0, "XSRF-TOKEN=", 0, "XSRF-TOKEN=".length())) {
                    int end = header.indexOf(';');
                    String token = end < 0
                            ? header.substring("XSRF-TOKEN=".length())
                            : header.substring("XSRF-TOKEN=".length(), end);
                    if (!token.isBlank()) {
                        return token;
                    }
                }
            }
            throw new CrawlException("EMPTY_BODY", "Alibaba CSRF token not found in Set-Cookie", null);
        } catch (SocketTimeoutException e) {
            throw new CrawlException("TIMEOUT", "Alibaba CSRF request timeout", e);
        } catch (IOException e) {
            throw new CrawlException("NETWORK_ERROR", "Alibaba CSRF IO error", e);
        }
    }

    private String joinTextArray(JsonNode array) {
        if (array == null || !array.isArray()) {
            return "";
        }
        List<String> values = new ArrayList<>();
        for (JsonNode node : array) {
            String value = node.isString() ? node.asString("") : node.path("name").asString("");
            if (!value.isBlank()) {
                values.add(value);
            }
        }
        return String.join("/", values);
    }

    private LocalDateTime parseEpochMillis(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        long millis = node.asLong(0);
        return millis <= 0 ? null : LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), CHINA_ZONE);
    }

    private record Batch(long id, String jobType, String name, Integer year) {
    }
}
