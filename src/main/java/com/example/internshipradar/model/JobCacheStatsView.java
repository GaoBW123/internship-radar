package com.example.internshipradar.model;

public record JobCacheStatsView(
        boolean enabled,
        long version,
        long l1Hits,
        long l2Hits,
        long dbLoads,
        long l1Size,
        long invalidations,
        long l1TtlSeconds,
        long l2TtlSeconds
) {
}
