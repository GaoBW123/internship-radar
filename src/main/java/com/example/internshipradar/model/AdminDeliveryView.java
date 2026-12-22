package com.example.internshipradar.model;

import java.time.LocalDateTime;
import java.util.List;

public record AdminDeliveryView(
        Long id,
        String idempotencyKey,
        Long userId,
        Integer ruleId,
        String ruleName,
        List<Long> jobIds,
        String channel,
        String notifyTarget,
        String payloadSummary,
        String status,
        Integer retryCount,
        LocalDateTime nextRetryAt,
        LocalDateTime sentAt,
        String errorMsg,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
