package com.example.internshipradar.service;

import com.example.internshipradar.entity.JobPosting;
import com.example.internshipradar.entity.SubscriptionRule;
import lombok.Getter;
import org.roaringbitmap.RoaringBitmap;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Getter
public final class RuleIndexSnapshot {

    private final long version;
    private final int ruleCount;
    private final double buildMillis;
    private final long bitmapMemoryBytes;
    private final LocalDateTime builtAt;
    private final Map<Integer, SubscriptionRule> rulesById;
    private final Map<String, RoaringBitmap> companyRules;
    private final Map<String, RoaringBitmap> jobTypeRules;
    private final Map<String, RoaringBitmap> cityRules;
    private final Map<String, RoaringBitmap> tagRules;
    private final RoaringBitmap anyCompanyRules;
    private final RoaringBitmap anyJobTypeRules;
    private final RoaringBitmap anyCityRules;
    private final RoaringBitmap anyTagRules;

    public RuleIndexSnapshot(long version, int ruleCount, double buildMillis, long bitmapMemoryBytes,
                             LocalDateTime builtAt, Map<Integer, SubscriptionRule> rulesById,
                             Map<String, RoaringBitmap> companyRules,
                             Map<String, RoaringBitmap> jobTypeRules,
                             Map<String, RoaringBitmap> cityRules,
                             Map<String, RoaringBitmap> tagRules,
                             RoaringBitmap anyCompanyRules,
                             RoaringBitmap anyJobTypeRules,
                             RoaringBitmap anyCityRules,
                             RoaringBitmap anyTagRules) {
        this.version = version;
        this.ruleCount = ruleCount;
        this.buildMillis = buildMillis;
        this.bitmapMemoryBytes = bitmapMemoryBytes;
        this.builtAt = builtAt;
        this.rulesById = rulesById;
        this.companyRules = companyRules;
        this.jobTypeRules = jobTypeRules;
        this.cityRules = cityRules;
        this.tagRules = tagRules;
        this.anyCompanyRules = anyCompanyRules;
        this.anyJobTypeRules = anyJobTypeRules;
        this.anyCityRules = anyCityRules;
        this.anyTagRules = anyTagRules;
    }

    /**
     * 返回当前岗位的候选规则位图。位图只做过滤，创建时间、排除词等仍需在候选集合上做精确校验。
     * 所有 any* 位图都会先 clone，避免并发请求修改索引内部状态。
     */
    public RoaringBitmap candidatesFor(JobPosting job) {
        RoaringBitmap candidates = anyCompanyRules.clone();
        mergeValue(candidates, companyRules, job.getCompanyCode());
        if (candidates.isEmpty()) {
            return candidates;
        }

        RoaringBitmap typeCandidates = anyJobTypeRules.clone();
        mergeValue(typeCandidates, jobTypeRules, job.getJobType());
        candidates.and(typeCandidates);
        if (candidates.isEmpty()) {
            return candidates;
        }

        RoaringBitmap cityCandidates = anyCityRules.clone();
        mergeValues(cityCandidates, cityRules, job.getCities());
        candidates.and(cityCandidates);
        if (candidates.isEmpty()) {
            return candidates;
        }

        RoaringBitmap tagCandidates = anyTagRules.clone();
        mergeValues(tagCandidates, tagRules, job.getTechTags());
        candidates.and(tagCandidates);
        return candidates;
    }

    private void mergeValue(RoaringBitmap target, Map<String, RoaringBitmap> index, String value) {
        if (value == null) {
            return;
        }
        RoaringBitmap rules = index.get(normalize(value));
        if (rules != null) {
            target.or(rules);
        }
    }

    private void mergeValues(RoaringBitmap target, Map<String, RoaringBitmap> index, List<String> values) {
        if (values == null) {
            return;
        }
        for (String value : values) {
            if (value != null) {
                RoaringBitmap rules = index.get(normalize(value));
                if (rules != null) {
                    target.or(rules);
                }
            }
        }
    }

    private String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
