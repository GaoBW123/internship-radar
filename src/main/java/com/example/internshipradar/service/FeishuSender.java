package com.example.internshipradar.service;

import com.example.internshipradar.entity.JobPosting;
import lombok.RequiredArgsConstructor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FeishuSender {

    private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient okHttpClient;
    private final ObjectMapper objectMapper;
    private final NotificationContentService contentService;

    public void send(String webhookUrl, String ruleName, List<JobPosting> jobs) {
        try {
            Map<String, Object> content = new LinkedHashMap<>();
            content.put("text", contentService.buildFeishuText(ruleName, jobs));
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("msg_type", "text");
            payload.put("content", content);
            String json = objectMapper.writeValueAsString(payload);
            Request request = new Request.Builder()
                    .url(webhookUrl)
                    .post(RequestBody.create(json, JSON_MEDIA))
                    .build();
            try (Response response = okHttpClient.newCall(request).execute()) {
                String body = response.body() == null ? "" : response.body().string();
                if (!response.isSuccessful()) {
                    throw new IllegalStateException("飞书 Webhook 请求失败，HTTP " + response.code());
                }
                JsonNode responseJson = objectMapper.readTree(body);
                int code = responseJson.path("code").asInt(0);
                int statusCode = responseJson.path("StatusCode").asInt(0);
                if (code != 0 || statusCode != 0) {
                    String message = responseJson.path("msg").asText(responseJson.path("StatusMessage").asText(""));
                    throw new IllegalStateException("飞书 Webhook 返回错误：" + message);
                }
            }
        } catch (IllegalStateException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException("飞书 Webhook 发送失败：" + exception.getMessage(), exception);
        }
    }
}
