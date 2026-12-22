package com.example.internshipradar.service;

import com.example.internshipradar.config.JobCacheProperties;
import com.example.internshipradar.model.JobCacheStatsView;
import com.example.internshipradar.model.JobPage;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobPageCacheService {

    public static final String INVALIDATION_CHANNEL = "radar:jobs:cache:invalidate";
    private static final String VERSION_KEY = "radar:jobs:cache:version";
    private static final String PAGE_KEY_PREFIX = "radar:jobs:page:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final JobCacheProperties properties;
    private final AtomicLong version = new AtomicLong();
    private final AtomicLong l1Hits = new AtomicLong();
    private final AtomicLong l2Hits = new AtomicLong();
    private final AtomicLong dbLoads = new AtomicLong();
    private final AtomicLong invalidations = new AtomicLong();
    private final ConcurrentHashMap<String, CompletableFuture<JobPage>> inFlightLoads = new ConcurrentHashMap<>();
    private Cache<String, JobPage> l1;

    @PostConstruct
    public void initialize() {
        l1 = Caffeine.newBuilder()
                .maximumSize(Math.max(1, properties.getMaxEntries()))
                .expireAfterWrite(Math.max(1, properties.getL1TtlSeconds()), TimeUnit.SECONDS)
                .build();
        if (!properties.isEnabled()) {
            return;
        }
        try {
            String remoteVersion = redisTemplate.opsForValue().get(VERSION_KEY);
            if (StringUtils.hasText(remoteVersion)) {
                version.set(Long.parseLong(remoteVersion));
            }
        } catch (Exception exception) {
            log.warn("读取岗位缓存版本失败，将使用本地版本: {}", exception.getMessage());
        }
    }

    public JobPage getOrLoad(String baseKey, Supplier<JobPage> loader) {
        if (!properties.isEnabled() || l1 == null) {
            return loader.get();
        }
        String cacheKey = cacheKey(baseKey);
        JobPage local = l1.getIfPresent(cacheKey);
        if (local != null) {
            l1Hits.incrementAndGet();
            return local;
        }
        try {
            String json = redisTemplate.opsForValue().get(cacheKey);
            if (StringUtils.hasText(json)) {
                JobPage page = objectMapper.readValue(json, JobPage.class);
                l1.put(cacheKey, page);
                l2Hits.incrementAndGet();
                return page;
            }
        } catch (Exception exception) {
            log.debug("岗位页 Redis 缓存读取失败，回源数据库: {}", exception.getMessage());
        }

        CompletableFuture<JobPage> mine = new CompletableFuture<>();
        CompletableFuture<JobPage> existing = inFlightLoads.putIfAbsent(cacheKey, mine);
        if (existing != null) {
            try {
                return existing.get(10, TimeUnit.SECONDS);
            } catch (ExecutionException exception) {
                if (exception.getCause() instanceof RuntimeException runtime) {
                    throw runtime;
                }
                throw new IllegalStateException("岗位页缓存加载失败", exception.getCause());
            } catch (TimeoutException exception) {
                throw new IllegalStateException("岗位页缓存加载超时", exception);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("岗位页缓存加载被中断", exception);
            }
        }
        try {
            JobPage page = loader.get();
            dbLoads.incrementAndGet();
            l1.put(cacheKey, page);
            try {
                String json = objectMapper.writeValueAsString(page);
                long ttl = Math.max(1, properties.getL2TtlSeconds());
                redisTemplate.opsForValue().set(cacheKey, json, Duration.ofSeconds(ttl));
            } catch (Exception exception) {
                log.debug("岗位页 Redis 缓存写入失败: {}", exception.getMessage());
            }
            mine.complete(page);
            return page;
        } catch (RuntimeException exception) {
            mine.completeExceptionally(exception);
            throw exception;
        } finally {
            inFlightLoads.remove(cacheKey, mine);
        }
    }

    /**
     * 岗位数据变更后调用：递增 Redis 中的全局版本号并通过 Pub/Sub 通知其他实例清理本地 L1。
     * 旧版本 L2 key 不再被访问，由 TTL 自然淘汰。
     */
    public void invalidateAll() {
        if (!properties.isEnabled() || l1 == null) {
            return;
        }
        long newVersion;
        try {
            Long remote = redisTemplate.opsForValue().increment(VERSION_KEY);
            newVersion = remote == null ? version.incrementAndGet() : remote;
            redisTemplate.convertAndSend(INVALIDATION_CHANNEL, String.valueOf(newVersion));
        } catch (Exception exception) {
            newVersion = version.incrementAndGet();
            log.warn("Redis 缓存失效广播失败，回退到本地版本: {}", exception.getMessage());
        }
        version.set(Math.max(version.get(), newVersion));
        l1.invalidateAll();
        invalidations.incrementAndGet();
    }

    public void onInvalidationMessage(String payload) {
        if (l1 != null) {
            l1.invalidateAll();
        }
        try {
            long remote = Long.parseLong(payload);
            version.set(Math.max(version.get(), remote));
        } catch (NumberFormatException exception) {
            log.debug("忽略无法解析的缓存失效消息: {}", payload);
        }
    }

    @Scheduled(initialDelay = 2000, fixedDelayString = "${radar.cache.version-sync-ms:2000}")
    public void syncVersion() {
        if (!properties.isEnabled()) {
            return;
        }
        try {
            String remoteValue = redisTemplate.opsForValue().get(VERSION_KEY);
            if (!StringUtils.hasText(remoteValue)) {
                return;
            }
            long remote = Long.parseLong(remoteValue);
            if (remote > version.get()) {
                version.set(remote);
                if (l1 != null) {
                    l1.invalidateAll();
                }
            }
        } catch (Exception exception) {
            log.debug("岗位缓存版本同步失败: {}", exception.getMessage());
        }
    }

    public JobCacheStatsView stats() {
        return new JobCacheStatsView(
                properties.isEnabled(),
                version.get(),
                l1Hits.get(),
                l2Hits.get(),
                dbLoads.get(),
                l1 == null ? 0 : l1.estimatedSize(),
                invalidations.get(),
                properties.getL1TtlSeconds(),
                properties.getL2TtlSeconds()
        );
    }

    private String cacheKey(String baseKey) {
        return PAGE_KEY_PREFIX + version.get() + ":" + sha256Hex(baseKey);
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
