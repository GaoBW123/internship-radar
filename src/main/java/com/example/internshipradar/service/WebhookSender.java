package com.example.internshipradar.service;

import com.example.internshipradar.entity.DeliveryRecord;
import com.example.internshipradar.entity.JobPosting;
import com.example.internshipradar.entity.SubscriptionRule;
import lombok.RequiredArgsConstructor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

@Service
@RequiredArgsConstructor
public class WebhookSender {

    private static final MediaType JSON_MEDIA = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient okHttpClient;
    private final ObjectMapper objectMapper;
    private final NotificationContentService contentService;

    public void send(String webhookUrl, SubscriptionRule rule, DeliveryRecord delivery, List<JobPosting> jobs) {
        try {
            String json = objectMapper.writeValueAsString(
                    contentService.buildWebhookPayload(delivery, rule, jobs));
            Request request = new Request.Builder()
                    .url(webhookUrl)
                    .header("X-Radar-Event", "RADAR_DIGEST")
                    .post(RequestBody.create(json, JSON_MEDIA))
                    .build();
            try (Response response = okHttpClient.newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    throw new IllegalStateException("Webhook 请求失败，HTTP " + response.code());
                }
            }
        } catch (IllegalStateException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException("Webhook 发送失败：" + exception.getMessage(), exception);
        }
    }
}
