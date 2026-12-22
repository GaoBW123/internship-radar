package com.example.internshipradar.model;

import java.util.List;

public record MatchBenchmarkResult(
        int activeRules,
        int startJobId,
        int warmupEvents,
        long warmupMatched,
        int eventsPerPass,
        long heapUsedMbBefore,
        long heapUsedMbAfter,
        long indexVersion,
        int indexRuleCount,
        double indexBuildMillis,
        long indexBitmapBytes,
        List<PassResult> passes
) {

    public record PassResult(
            int pass,
            int events,
            long matchedCandidates,
            double avgMs,
            double p50Ms,
            double p95Ms,
            double p99Ms,
            double maxMs
    ) {
    }
}
