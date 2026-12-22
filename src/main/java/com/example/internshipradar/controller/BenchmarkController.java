package com.example.internshipradar.controller;

import com.example.internshipradar.model.MatchBenchmarkResult;
import com.example.internshipradar.service.BaselineBenchmarkService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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

    @PostMapping("/match")
    public MatchBenchmarkResult match(
            @RequestParam(defaultValue = "1") long startJobId,
            @RequestParam(defaultValue = "50") int warmup,
            @RequestParam(defaultValue = "500") int events,
            @RequestParam(defaultValue = "1") int passes) {
        return baselineBenchmarkService.runMatchBenchmark(startJobId, warmup, events, passes);
    }
}
