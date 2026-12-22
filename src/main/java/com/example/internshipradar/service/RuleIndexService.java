package com.example.internshipradar.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.config.WorkloadContext;
import com.example.internshipradar.config.WorkloadPool;
import com.example.internshipradar.entity.SubscriptionRule;
import com.example.internshipradar.mapper.SubscriptionRuleMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.roaringbitmap.RoaringBitmap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Service
@RequiredArgsConstructor
public class RuleIndexService {

    private final SubscriptionRuleMapper subscriptionRuleMapper;
    private final JdbcTemplate jdbcTemplate;
    private final AtomicReference<RuleIndexSnapshot> current = new AtomicReference<>();
    private final AtomicLong versionSequence = new AtomicLong();
    private final Object rebuildLock = new Object();
    private volatile String lastFingerprint;

    @PostConstruct
    public void initialize() {
        refreshIfChanged();
    }

    /**
     * 定时检查规则表指纹，只有规则发生变化才重建。重建期间继续使用旧快照，完成后原子替换。
     */
    @Scheduled(initialDelay = 2000, fixedDelayString = "${radar.matching.index-refresh-ms:2000}")
    public void refreshIfChanged() {
        try {
            synchronized (rebuildLock) {
                String fingerprint = readFingerprint();
                if (current.get() != null && fingerprint.equals(lastFingerprint)) {
                    return;
                }
                RuleIndexSnapshot snapshot = buildSnapshot();
                current.set(snapshot);
                lastFingerprint = fingerprint;
                log.info("规则索引已重建: version={}, indexedRules={}, buildMs={}, bitmapBytes={}",
                        snapshot.getVersion(), snapshot.getRuleCount(), snapshot.getBuildMillis(),
                        snapshot.getBitmapMemoryBytes());
            }
        } catch (Exception exception) {
            log.warn("规则索引刷新失败，继续使用旧快照: {}", exception.getMessage());
        }
    }

    public RuleIndexSnapshot snapshot() {
        RuleIndexSnapshot snapshot = current.get();
        if (snapshot != null) {
            return snapshot;
        }
        synchronized (rebuildLock) {
            snapshot = current.get();
            if (snapshot == null) {
                snapshot = buildSnapshot();
                current.set(snapshot);
                lastFingerprint = readFingerprint();
            }
            return snapshot;
        }
    }

    public RuleIndexSnapshot rebuildNow() {
        synchronized (rebuildLock) {
            String fingerprint = readFingerprint();
            RuleIndexSnapshot snapshot = buildSnapshot();
            current.set(snapshot);
            lastFingerprint = fingerprint;
            log.info("规则索引强制重建: version={}, indexedRules={}, buildMs={}, bitmapBytes={}",
                    snapshot.getVersion(), snapshot.getRuleCount(), snapshot.getBuildMillis(),
                    snapshot.getBitmapMemoryBytes());
            return snapshot;
        }
    }

    private String readFingerprint() {
        return WorkloadContext.call(WorkloadPool.MATCHING, () -> jdbcTemplate.queryForObject(
                """
                SELECT CONCAT(COUNT(*), ':', COALESCE(SUM(version), 0), ':', COALESCE(MAX(id), 0),
                              ':', COALESCE(UNIX_TIMESTAMP(MAX(updated_at)), 0))
                FROM subscription_rule
                """,
                String.class));
    }

    private RuleIndexSnapshot buildSnapshot() {
        long startedAt = System.nanoTime();
        List<SubscriptionRule> rules = WorkloadContext.call(WorkloadPool.MATCHING,
                () -> subscriptionRuleMapper.selectList(
                        Wrappers.<SubscriptionRule>lambdaQuery()
                                .eq(SubscriptionRule::getEnabled, true)
                                .orderByAsc(SubscriptionRule::getId)));

        Map<Integer, SubscriptionRule> rulesById = new LinkedHashMap<>();
        Map<String, RoaringBitmap> companyRules = new HashMap<>();
        Map<String, RoaringBitmap> jobTypeRules = new HashMap<>();
        Map<String, RoaringBitmap> cityRules = new HashMap<>();
        Map<String, RoaringBitmap> tagRules = new HashMap<>();
        RoaringBitmap anyCompanyRules = new RoaringBitmap();
        RoaringBitmap anyJobTypeRules = new RoaringBitmap();
        RoaringBitmap anyCityRules = new RoaringBitmap();
        RoaringBitmap anyTagRules = new RoaringBitmap();

        for (SubscriptionRule rule : rules) {
            if (!isDeliverable(rule) || rule.getId() == null) {
                continue;
            }
            int ruleId = rule.getId();
            rulesById.put(ruleId, rule);
            addIndexValues(anyCompanyRules, companyRules, rule.getCompanies(), ruleId);
            addIndexValues(anyJobTypeRules, jobTypeRules, rule.getJobTypes(), ruleId);
            addIndexValues(anyCityRules, cityRules, rule.getCities(), ruleId);
            addIndexValues(anyTagRules, tagRules, rule.getIncludeTags(), ruleId);
        }

        optimize(anyCompanyRules);
        optimize(anyJobTypeRules);
        optimize(anyCityRules);
        optimize(anyTagRules);
        optimize(companyRules);
        optimize(jobTypeRules);
        optimize(cityRules);
        optimize(tagRules);

        long bitmapBytes = sizeOf(anyCompanyRules) + sizeOf(anyJobTypeRules)
                + sizeOf(anyCityRules) + sizeOf(anyTagRules)
                + sizeOf(companyRules) + sizeOf(jobTypeRules)
                + sizeOf(cityRules) + sizeOf(tagRules);
        double buildMillis = Math.round((System.nanoTime() - startedAt) / 1_000.0) / 1_000.0;
        return new RuleIndexSnapshot(
                versionSequence.incrementAndGet(),
                rulesById.size(),
                buildMillis,
                bitmapBytes,
                LocalDateTime.now(),
                Collections.unmodifiableMap(rulesById),
                Collections.unmodifiableMap(companyRules),
                Collections.unmodifiableMap(jobTypeRules),
                Collections.unmodifiableMap(cityRules),
                Collections.unmodifiableMap(tagRules),
                anyCompanyRules,
                anyJobTypeRules,
                anyCityRules,
                anyTagRules
        );
    }

    private void addIndexValues(RoaringBitmap anyRules, Map<String, RoaringBitmap> index,
                                List<String> values, int ruleId) {
        if (values == null || values.isEmpty()) {
            anyRules.add(ruleId);
            return;
        }
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                index.computeIfAbsent(normalize(value), key -> new RoaringBitmap()).add(ruleId);
            }
        }
    }

    private void optimize(Map<String, RoaringBitmap> index) {
        index.values().forEach(RuleIndexService::optimize);
    }

    private static void optimize(RoaringBitmap bitmap) {
        bitmap.runOptimize();
    }

    private long sizeOf(Map<String, RoaringBitmap> index) {
        return index.values().stream().mapToLong(RoaringBitmap::getLongSizeInBytes).sum();
    }

    private static long sizeOf(RoaringBitmap bitmap) {
        return bitmap.getLongSizeInBytes();
    }

    private String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isDeliverable(SubscriptionRule rule) {
        if (!Boolean.TRUE.equals(rule.getEnabled()) || rule.getUserId() == null) {
            return false;
        }
        if (!StringUtils.hasText(rule.getNotifyChannel()) || !StringUtils.hasText(rule.getNotifyTarget())) {
            return false;
        }
        return !rule.getNotifyTarget().toLowerCase(Locale.ROOT).contains("replace-with-your-token");
    }
}
