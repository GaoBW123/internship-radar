package com.example.internshipradar.controller;

import com.example.internshipradar.model.MatchBenchmarkResult;
import com.example.internshipradar.model.IndexBenchmarkResult;
import com.example.internshipradar.model.HotCacheStatsView;
import com.example.internshipradar.model.JobCacheStatsView;
import com.example.internshipradar.model.RateLimitProbeResult;
import com.example.internshipradar.service.BaselineBenchmarkService;
import com.example.internshipradar.service.ChannelRateLimiter;
import com.example.internshipradar.service.HotJobCacheService;
import com.example.internshipradar.service.JobPageCacheService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/bench")
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "radar.bench", name = "enabled", havingValue = "true")
public class BenchmarkController {

    private final BaselineBenchmarkService baselineBenchmarkService;
    private final JobPageCacheService jobPageCacheService;
    private final ChannelRateLimiter channelRateLimiter;
    private final HotJobCacheService hotJobCacheService;

    @PostMapping("/match")
    public MatchBenchmarkResult match(
            @RequestParam(defaultValue = "1") long startJobId,
            @RequestParam(defaultValue = "50") int warmup,
            @RequestParam(defaultValue = "500") int events,
            @RequestParam(defaultValue = "1") int passes) {
        return baselineBenchmarkService.runMatchBenchmark(startJobId, warmup, events, passes);
    }

    @PostMapping("/rule-index/rebuild")
    public IndexBenchmarkResult rebuildRuleIndex() {
        return baselineBenchmarkService.rebuildRuleIndex();
    }

    @PostMapping("/cache/invalidate")
    public void invalidateJobCache() {
        jobPageCacheService.invalidateAll();
    }

    @GetMapping("/cache/stats")
    public JobCacheStatsView cacheStats() {
        return jobPageCacheService.stats();
    }

    @PostMapping("/rate-limit/probe")
    public RateLimitProbeResult probeRateLimit(
            @RequestParam(defaultValue = "EMAIL") String channel,
            @RequestParam(defaultValue = "20") int attempts) {
        return channelRateLimiter.probe(channel, Math.max(1, Math.min(10_000, attempts)));
    }

    @GetMapping("/hot-cache/stats")
    public HotCacheStatsView hotCacheStats() {
        return hotJobCacheService.stats();
    }

    @PostMapping("/hot-cache/invalidate")
    public void invalidateHotCache() {
        hotJobCacheService.invalidateAll();
    }
}
