package com.example.internshipradar.service;

import com.example.internshipradar.config.HotCacheProperties;
import com.example.internshipradar.model.HotCacheStatsView;
import com.example.internshipradar.model.HotJobPage;
import com.example.internshipradar.model.JobPage;
import com.github.benmanes.caffeine.cache.CacheLoader;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class HotJobCacheService {

    private final JobQueryService jobQueryService;
    private final HotCacheProperties properties;
    private LoadingCache<Integer, HotJobPage> cache;
    private ExecutorService refreshExecutor;

    @PostConstruct
    public void initialize() {
        long logicalTtl = Math.max(1, properties.getLogicalTtlSeconds());
        long physicalTtl = Math.max(logicalTtl + 1, properties.getPhysicalTtlSeconds());
        refreshExecutor = Executors.newFixedThreadPool(
                Math.max(1, properties.getRefreshThreads()),
                runnable -> {
                    Thread thread = new Thread(runnable, "hot-job-cache-refresh");
                    thread.setDaemon(true);
                    return thread;
                });
        CacheLoader<Integer, HotJobPage> loader = limit -> {
            JobPage page = jobQueryService.query(null, null, null, null, "ONLINE", null, limit);
            return new HotJobPage(page.items(), LocalDateTime.now());
        };
        cache = Caffeine.newBuilder()
                .maximumSize(Math.max(1, properties.getMaxEntries()))
                .expireAfterWrite(Duration.ofSeconds(physicalTtl))
                .executor(refreshExecutor)
                .recordStats()
                .build(loader);
        log.info("热门榜单缓存初始化: logicalTtl={}s, physicalTtl={}s, threads={}",
                logicalTtl, physicalTtl, Math.max(1, properties.getRefreshThreads()));
    }

    public HotJobPage getHot(Integer requestedLimit) {
        int limit = normalizeLimit(requestedLimit);
        HotJobPage cached = cache.getIfPresent(limit);
        if (cached == null) {
            // 冷启动：当前请求等待一次加载；Caffeine 对同一 key 的首次加载做互斥合并。
            return cache.get(limit);
        }
        long logicalTtlSeconds = Math.max(1, properties.getLogicalTtlSeconds());
        if (!cached.generatedAt().plusSeconds(logicalTtlSeconds).isAfter(LocalDateTime.now())) {
            // 已过逻辑过期时间：先返回旧值，后台异步刷新；Caffeine.refresh 对同一 key 去重。
            cache.refresh(limit);
        }
        return cached;
    }

    public void invalidateAll() {
        if (cache != null) {
            cache.invalidateAll();
        }
    }

    public HotCacheStatsView stats() {
        CacheStats stats = cache.stats();
        return new HotCacheStatsView(
                Math.max(1, properties.getLogicalTtlSeconds()),
                Math.max(2, properties.getPhysicalTtlSeconds()),
                stats.hitCount(),
                stats.missCount(),
                stats.loadSuccessCount(),
                stats.loadFailureCount(),
                TimeUnit.NANOSECONDS.toMillis(stats.totalLoadTime()),
                cache.estimatedSize(),
                properties.getDefaultLimit(),
                properties.getMaxLimit()
        );
    }

    @PreDestroy
    public void shutdown() {
        if (cache != null) {
            cache.invalidateAll();
        }
        if (refreshExecutor != null) {
            refreshExecutor.shutdownNow();
        }
    }

    private int normalizeLimit(Integer requestedLimit) {
        int defaultLimit = Math.max(1, properties.getDefaultLimit());
        int maxLimit = Math.max(defaultLimit, properties.getMaxLimit());
        int limit = requestedLimit == null ? defaultLimit : requestedLimit;
        return Math.max(1, Math.min(limit, maxLimit));
    }
}
