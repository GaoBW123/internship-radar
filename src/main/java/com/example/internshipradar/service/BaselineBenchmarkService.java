package com.example.internshipradar.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.config.WorkloadContext;
import com.example.internshipradar.config.WorkloadPool;
import com.example.internshipradar.entity.JobPosting;
import com.example.internshipradar.entity.SubscriptionRule;
import com.example.internshipradar.mapper.JobPostingMapper;
import com.example.internshipradar.mapper.SubscriptionRuleMapper;
import com.example.internshipradar.model.ApiException;
import com.example.internshipradar.model.IndexBenchmarkResult;
import com.example.internshipradar.model.MatchBenchmarkResult;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "radar.bench", name = "enabled", havingValue = "true")
public class BaselineBenchmarkService {

    private final MatchingService matchingService;
    private final RuleIndexService ruleIndexService;
    private final JobPostingMapper jobPostingMapper;
    private final SubscriptionRuleMapper subscriptionRuleMapper;

    public MatchBenchmarkResult runMatchBenchmark(long startJobId, int warmupEvents,
                                                  int eventsPerPass, int passes) {
        return WorkloadContext.call(WorkloadPool.MATCHING,
                () -> runMatchBenchmarkInternal(startJobId, warmupEvents, eventsPerPass, passes));
    }

    private MatchBenchmarkResult runMatchBenchmarkInternal(long startJobId, int warmupEvents,
                                                           int eventsPerPass, int passes) {
        if (startJobId <= 0) {
            throw ApiException.badRequest("startJobId 必须大于 0");
        }
        if (warmupEvents < 0 || eventsPerPass <= 0 || passes <= 0 || passes > 5) {
            throw ApiException.badRequest("参数必须满足 warmup>=0、events>0、1<=passes<=5");
        }
        long needed = (long) warmupEvents + (long) eventsPerPass * passes;
        if (needed > 50_000) {
            throw ApiException.badRequest("单次基准最多处理 50000 个岗位事件");
        }

        List<JobPosting> jobs = jobPostingMapper.selectList(
                Wrappers.<JobPosting>lambdaQuery()
                        .select(JobPosting::getId)
                        .ge(JobPosting::getId, startJobId)
                        .orderByAsc(JobPosting::getId)
                        .last("LIMIT " + needed));
        if (jobs.size() < needed) {
            throw ApiException.badRequest("可用的基准岗位不足，需要 " + needed + " 个，实际 " + jobs.size() + " 个");
        }

        long activeRules = subscriptionRuleMapper.selectCount(
                Wrappers.<SubscriptionRule>lambdaQuery().eq(SubscriptionRule::getEnabled, true));
        RuleIndexSnapshot indexSnapshot = ruleIndexService.snapshot();
        long heapBefore = usedHeapMb();

        int cursor = 0;
        long warmupMatched = 0;
        for (int i = 0; i < warmupEvents; i++) {
            warmupMatched += matchingService.matchJob(jobs.get(cursor++).getId());
        }

        List<MatchBenchmarkResult.PassResult> results = new ArrayList<>();
        for (int pass = 1; pass <= passes; pass++) {
            long[] elapsedNanos = new long[eventsPerPass];
            long matched = 0;
            for (int i = 0; i < eventsPerPass; i++) {
                Long jobId = jobs.get(cursor++).getId();
                long startedAt = System.nanoTime();
                matched += matchingService.matchJob(jobId);
                elapsedNanos[i] = System.nanoTime() - startedAt;
            }
            results.add(toResult(pass, elapsedNanos, matched));
        }

        return new MatchBenchmarkResult(
                Math.toIntExact(activeRules),
                Math.toIntExact(startJobId),
                warmupEvents,
                warmupMatched,
                eventsPerPass,
                heapBefore,
                usedHeapMb(),
                indexSnapshot.getVersion(),
                indexSnapshot.getRuleCount(),
                indexSnapshot.getBuildMillis(),
                indexSnapshot.getBitmapMemoryBytes(),
                results
        );
    }

    public IndexBenchmarkResult rebuildRuleIndex() {
        long heapBefore = usedHeapMb();
        RuleIndexSnapshot snapshot = ruleIndexService.rebuildNow();
        return new IndexBenchmarkResult(
                snapshot.getVersion(),
                snapshot.getRuleCount(),
                snapshot.getBuildMillis(),
                snapshot.getBitmapMemoryBytes(),
                heapBefore,
                usedHeapMb()
        );
    }

    private MatchBenchmarkResult.PassResult toResult(int pass, long[] elapsedNanos, long matched) {
        long[] sorted = elapsedNanos.clone();
        Arrays.sort(sorted);
        double sum = 0;
        for (long value : elapsedNanos) {
            sum += value;
        }
        return new MatchBenchmarkResult.PassResult(
                pass,
                sorted.length,
                matched,
                millis(sum / sorted.length),
                millis(percentile(sorted, 0.50)),
                millis(percentile(sorted, 0.95)),
                millis(percentile(sorted, 0.99)),
                millis(sorted[sorted.length - 1])
        );
    }

    private double percentile(long[] sorted, double percentile) {
        int index = (int) Math.ceil(percentile * sorted.length) - 1;
        index = Math.max(0, Math.min(sorted.length - 1, index));
        return sorted[index];
    }

    private double millis(double nanos) {
        return Math.round(nanos / 10_000.0) / 100.0;
    }

    private long usedHeapMb() {
        Runtime runtime = Runtime.getRuntime();
        return (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024);
    }
}
