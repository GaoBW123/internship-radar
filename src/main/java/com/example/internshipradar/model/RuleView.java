package com.example.internshipradar.model;

import java.time.LocalDateTime;
import java.util.List;

public record RuleView(
        Integer id,
        Long userId,
        String ruleName,
        List<String> companies,
        List<String> jobTypes,
        List<String> cities,
        List<String> includeTags,
        List<String> excludeWords,
        String notifyChannel,
        String notifyTarget,
        Integer aggWindowSec,
        boolean enabled,
        Integer version,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
