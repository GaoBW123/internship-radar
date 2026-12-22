package com.example.internshipradar.adapter;

import com.example.internshipradar.model.CrawlException;
import lombok.RequiredArgsConstructor;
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

@Component
@RequiredArgsConstructor
public class PublicApiHttp {

    private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient okHttpClient;
    private final ObjectMapper objectMapper;

    public JsonNode executeJson(Request request, String label) {
        try (Response resp = okHttpClient.newCall(request).execute()) {
            if (!resp.isSuccessful()) {
                throw new CrawlException("HTTP_" + resp.code(), label + " HTTP error: " + resp.code(), null);
            }
            String body = resp.body() != null ? resp.body().string() : "";
            if (body.isBlank()) {
                throw new CrawlException("EMPTY_BODY", label + " returned empty body", null);
            }
            return objectMapper.readTree(body);
        } catch (SocketTimeoutException e) {
            throw new CrawlException("TIMEOUT", label + " request timeout", e);
        } catch (JacksonException e) {
            throw new CrawlException("PARSE_ERROR", label + " JSON parse failed", e);
        } catch (IOException e) {
            throw new CrawlException("NETWORK_ERROR", label + " IO error", e);
        }
    }

    public RequestBody jsonBody(Object payload, String label) {
        try {
            return RequestBody.create(objectMapper.writeValueAsString(payload), JSON_MEDIA);
        } catch (JacksonException e) {
            throw new CrawlException("PARSE_ERROR", label + " request body serialize failed", e);
        }
    }

    public void sleepQuietly(long milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "" : value.asString("");
    }

    public String idText(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return "";
        }
        return value.isNumber() ? Long.toString(value.asLong()) : value.asString("");
    }
}
