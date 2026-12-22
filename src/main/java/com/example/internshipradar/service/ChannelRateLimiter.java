package com.example.internshipradar.service;

import com.example.internshipradar.config.ChannelRateLimitProperties;
import com.example.internshipradar.model.RateLimitProbeResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChannelRateLimiter {

    private static final String TOKEN_BUCKET_LUA = """
            local key = KEYS[1]
            local capacity = tonumber(ARGV[1])
            local refillPerSecond = tonumber(ARGV[2])
            local ttlSeconds = tonumber(ARGV[3])
            local now = redis.call('TIME')
            local nowMs = tonumber(now[1]) * 1000 + math.floor(tonumber(now[2]) / 1000)
            local bucket = redis.call('HMGET', key, 'tokens', 'ts')
            local tokens = tonumber(bucket[1])
            local lastMs = tonumber(bucket[2])
            if tokens == nil then
                tokens = capacity
                lastMs = nowMs
            end
            local elapsed = math.max(0, nowMs - lastMs)
            tokens = math.min(capacity, tokens + elapsed * refillPerSecond / 1000)
            local allowed = 0
            if tokens >= 1 then
                tokens = tokens - 1
                allowed = 1
            end
            redis.call('HSET', key, 'tokens', tostring(tokens), 'ts', tostring(nowMs))
            redis.call('PEXPIRE', key, ttlSeconds * 1000)
            return allowed
            """;
    private static final DefaultRedisScript<Long> TOKEN_BUCKET_SCRIPT =
            new DefaultRedisScript<>(TOKEN_BUCKET_LUA, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final ChannelRateLimitProperties properties;

    public boolean tryAcquire(String channel) {
        if (!properties.isEnabled()) {
            return true;
        }
        String normalized = normalize(channel);
        long qps = resolveQps(normalized);
        if (qps <= 0) {
            return true;
        }
        long capacity = Math.max(1, Math.round(qps * Math.max(1.0, properties.getBurstMultiplier())));
        try {
            Long result = redisTemplate.execute(
                    TOKEN_BUCKET_SCRIPT,
                    List.of("radar:rate:" + normalized),
                    String.valueOf(capacity),
                    String.valueOf(qps),
                    String.valueOf(Math.max(1, properties.getBucketTtlSeconds())));
            return result == null || result == 1L;
        } catch (Exception exception) {
            // Redis 故障时放行，避免限流器成为整个触达链路的新单点。
            log.warn("渠道限流器 Redis 调用失败，按放行处理: {}", exception.getMessage());
            return true;
        }
    }

    public RateLimitProbeResult probe(String channel, int attempts) {
        int allowed = 0;
        int denied = 0;
        for (int i = 0; i < attempts; i++) {
            if (tryAcquire(channel)) {
                allowed++;
            } else {
                denied++;
            }
        }
        return new RateLimitProbeResult(normalize(channel), resolveQps(normalize(channel)), attempts, allowed, denied);
    }

    private long resolveQps(String normalizedChannel) {
        for (Map.Entry<String, Long> entry : properties.getChannelQps().entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(normalizedChannel)
                    && entry.getValue() != null) {
                return entry.getValue();
            }
        }
        return properties.getDefaultQps();
    }

    private String normalize(String channel) {
        return channel == null ? "" : channel.trim().toUpperCase(Locale.ROOT);
    }
}
