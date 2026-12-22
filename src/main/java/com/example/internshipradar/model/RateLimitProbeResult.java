package com.example.internshipradar.model;

public record RateLimitProbeResult(
        String channel,
        long qps,
        int attempts,
        int allowed,
        int denied
) {
}
