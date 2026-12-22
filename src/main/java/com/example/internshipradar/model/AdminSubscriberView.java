package com.example.internshipradar.model;

import java.time.LocalDateTime;
import java.util.List;

public record AdminSubscriberView(
        Long id,
        String email,
        String status,
        boolean confirmed,
        Integer ruleId,
        List<String> companies,
        List<String> jobTypes,
        List<String> cities,
        List<String> tags,
        List<String> excludeWords,
        Integer aggWindowSec,
        boolean ruleEnabled,
        LocalDateTime createdAt,
        LocalDateTime confirmedAt,
        LocalDateTime unsubscribedAt,
        LocalDateTime updatedAt
) {
}
