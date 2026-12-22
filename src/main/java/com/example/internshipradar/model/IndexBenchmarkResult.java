package com.example.internshipradar.model;

public record IndexBenchmarkResult(
        long indexVersion,
        int indexedRules,
        double buildMillis,
        long bitmapBytes,
        long heapUsedMbBefore,
        long heapUsedMbAfter
) {
}
