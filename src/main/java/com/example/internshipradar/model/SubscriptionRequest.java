package com.example.internshipradar.model;

import java.util.List;

public record SubscriptionRequest(
        String email,
        List<String> jobTypes,
        List<String> cities,
        List<String> tags,
        List<String> companies,
        List<String> excludeWords,
        Integer aggWindowSec
) {
}
