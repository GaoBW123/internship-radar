package com.example.internshipradar.model;

public record CrawlSourceView(
        String companyCode,
        boolean enabled,
        String disabledReason
) {
}
