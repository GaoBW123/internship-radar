package com.example.internshipradar.service;

import com.example.internshipradar.config.DispatchProperties;
import com.example.internshipradar.config.SubscriptionProperties;
import com.example.internshipradar.entity.DeliveryRecord;
import com.example.internshipradar.entity.JobPosting;
import com.example.internshipradar.entity.Subscriber;
import com.example.internshipradar.entity.SubscriptionRule;
import com.example.internshipradar.mapper.DeliveryRecordMapper;
import com.example.internshipradar.mapper.JobPostingMapper;
import com.example.internshipradar.mapper.SubscriberMapper;
import com.example.internshipradar.mapper.SubscriptionRuleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeliveryService {

    private final DeliveryRecordMapper deliveryRecordMapper;
    private final JobPostingMapper jobPostingMapper;
    private final SubscriptionRuleMapper subscriptionRuleMapper;
    private final SubscriberMapper subscriberMapper;
    private final DirectMailService directMailService;
    private final FeishuSender feishuSender;
    private final WebhookSender webhookSender;
    private final SubscriptionProperties subscriptionProperties;
    private final DispatchProperties dispatchProperties;
    private final ChannelRateLimiter channelRateLimiter;
    private final ObjectMapper objectMapper;

    @Transactional
    public void handleDispatch(String payload) {
        long deliveryId;
        try {
            JsonNode root = objectMapper.readTree(payload);
            deliveryId = root.path("deliveryId").asLong(0);
        } catch (Exception exception) {
            log.warn("忽略无法解析的 NOTIFY_DISPATCH 消息: {}", exception.getMessage());
            return;
        }
        if (deliveryId <= 0) {
            log.warn("NOTIFY_DISPATCH 消息缺少有效 deliveryId");
            return;
        }
        DeliveryRecord delivery = deliveryRecordMapper.selectById(deliveryId);
        if (delivery == null) {
            log.warn("投递记录不存在: deliveryId={}", deliveryId);
            return;
        }
        if ("SUCCESS".equals(delivery.getStatus())) {
            log.debug("投递已成功，忽略重复消息: deliveryId={}", deliveryId);
            return;
        }
        processDelivery(delivery);
    }

    private void processDelivery(DeliveryRecord delivery) {
        LocalDateTime now = LocalDateTime.now();
        SubscriptionRule rule = delivery.getRuleId() == null
                ? null
                : subscriptionRuleMapper.selectById(delivery.getRuleId());
        List<JobPosting> jobs = loadOnlineJobs(delivery.getJobIds());
        if (jobs.isEmpty()) {
            delivery.setStatus("DEAD");
            delivery.setRetryCount(delivery.getRetryCount() == null ? 0 : delivery.getRetryCount());
            delivery.setErrorMsg("批次内岗位均已下线或不存在");
            delivery.setNextRetryAt(null);
            delivery.setUpdatedAt(now);
            deliveryRecordMapper.updateById(delivery);
            log.warn("投递批次没有在线岗位，进入死信: deliveryId={}", delivery.getId());
            return;
        }

        try {
            String channel = delivery.getChannel() == null
                    ? ""
                    : delivery.getChannel().toUpperCase(Locale.ROOT);
            if (!channelRateLimiter.tryAcquire(channel)) {
                throw new IllegalStateException("渠道 " + channel + " 触发限流，稍后重试");
            }
            switch (channel) {
                case "EMAIL" -> directMailService.sendDigest(
                        delivery.getNotifyTarget(),
                        rule == null ? "岗位汇总" : rule.getRuleName(),
                        jobs,
                        buildManageUrl(delivery));
                case "FEISHU" -> feishuSender.send(
                        delivery.getNotifyTarget(),
                        rule == null ? "岗位汇总" : rule.getRuleName(),
                        jobs);
                case "WEBHOOK" -> webhookSender.send(
                        delivery.getNotifyTarget(), rule, delivery, jobs);
                default -> throw new IllegalArgumentException("不支持的投递渠道：" + channel);
            }
            delivery.setStatus("SUCCESS");
            delivery.setSentAt(now);
            delivery.setErrorMsg("");
            delivery.setNextRetryAt(null);
            delivery.setUpdatedAt(now);
            deliveryRecordMapper.updateById(delivery);
            log.info("投递成功: deliveryId={}, channel={}, jobs={}", delivery.getId(), channel, jobs.size());
        } catch (Exception exception) {
            markFailure(delivery, exception, now);
        }
    }

    private List<JobPosting> loadOnlineJobs(List<Long> jobIds) {
        if (jobIds == null || jobIds.isEmpty()) {
            return List.of();
        }
        Map<Long, JobPosting> jobById = new LinkedHashMap<>();
        for (JobPosting job : jobPostingMapper.selectBatchIds(jobIds)) {
            jobById.put(job.getId(), job);
        }
        List<JobPosting> result = new ArrayList<>();
        for (Long jobId : jobIds) {
            JobPosting job = jobById.get(jobId);
            if (job != null && "ONLINE".equals(job.getStatus())) {
                result.add(job);
            }
        }
        result.sort(Comparator
                .comparing(JobPosting::getFirstSeenAt,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(JobPosting::getId, Comparator.reverseOrder()));
        return result;
    }

    private void markFailure(DeliveryRecord delivery, Exception exception, LocalDateTime now) {
        int retries = (delivery.getRetryCount() == null ? 0 : delivery.getRetryCount()) + 1;
        int maxRetries = Math.max(1, dispatchProperties.getMaxDeliveryRetries());
        delivery.setRetryCount(retries);
        delivery.setErrorMsg(truncateError(exception));
        delivery.setUpdatedAt(now);
        if (retries >= maxRetries) {
            delivery.setStatus("DEAD");
            delivery.setNextRetryAt(null);
        } else {
            delivery.setStatus("FAILED");
            delivery.setNextRetryAt(now.plusSeconds(backoffSeconds(retries)));
        }
        deliveryRecordMapper.updateById(delivery);
        log.warn("投递失败: deliveryId={}, channel={}, retry={}, status={}, error={}",
                delivery.getId(), delivery.getChannel(), retries, delivery.getStatus(),
                delivery.getErrorMsg());
    }

    private long backoffSeconds(int retryCount) {
        long delay = 30L * (1L << Math.min(Math.max(retryCount - 1, 0), 6));
        return Math.min(delay, 1800L);
    }

    private String truncateError(Exception exception) {
        String message = StringUtils.hasText(exception.getMessage())
                ? exception.getMessage()
                : exception.getClass().getSimpleName();
        return message.length() > 500 ? message.substring(0, 500) : message;
    }

    private String buildManageUrl(DeliveryRecord delivery) {
        if (!"EMAIL".equalsIgnoreCase(delivery.getChannel()) || delivery.getUserId() == null) {
            return null;
        }
        Subscriber subscriber = subscriberMapper.selectById(delivery.getUserId());
        if (subscriber == null || !StringUtils.hasText(subscriber.getToken())
                || !StringUtils.hasText(subscriber.getEmail())
                || !subscriber.getEmail().equalsIgnoreCase(delivery.getNotifyTarget())) {
            return null;
        }
        String baseUrl = StringUtils.hasText(subscriptionProperties.getPublicBaseUrl())
                ? subscriptionProperties.getPublicBaseUrl().trim()
                : "http://127.0.0.1:5173";
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl + "/#/subscribe/manage?token=" + subscriber.getToken();
    }
}
