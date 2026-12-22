package com.example.internshipradar.model;

public record HotCacheStatsView(
        long logicalTtlSeconds,
        long physicalTtlSeconds,
        long hitCount,
        long missCount,
        long loadSuccessCount,
        long loadFailureCount,
        long totalLoadTimeMs,
        long cacheSize,
        int defaultLimit,
        int maxLimit
) {
}
