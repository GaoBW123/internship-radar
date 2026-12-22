package com.example.internshipradar.model;

import java.util.List;

public record RuleRequest(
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
        Boolean enabled
) {
}
