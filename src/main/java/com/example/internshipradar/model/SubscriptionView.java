package com.example.internshipradar.model;

import java.time.LocalDateTime;
import java.util.List;

public record SubscriptionView(
        Long userId,
        Integer ruleId,
        String email,
        String status,
        boolean confirmed,
        List<String> companies,
        List<String> jobTypes,
        List<String> cities,
        List<String> tags,
        List<String> excludeWords,
        Integer aggWindowSec,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime unsubscribedAt
) {
}
