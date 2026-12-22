package com.example.internshipradar.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.entity.DigestCandidate;
import com.example.internshipradar.entity.JobPosting;
import com.example.internshipradar.entity.SubscriptionRule;
import com.example.internshipradar.mapper.DigestCandidateMapper;
import com.example.internshipradar.mapper.JobPostingMapper;
import com.example.internshipradar.mapper.SubscriptionRuleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class MatchingService {

    private final ObjectMapper objectMapper;
    private final JobPostingMapper jobPostingMapper;
    private final SubscriptionRuleMapper subscriptionRuleMapper;
    private final DigestCandidateMapper digestCandidateMapper;

    public void handleJobChanged(String payload) {
        long jobId;
        try {
            JsonNode root = objectMapper.readTree(payload);
            jobId = root.path("jobId").asLong(0);
        } catch (Exception exception) {
            log.warn("忽略无法解析的 JOB_CHANGED 消息: {}", exception.getMessage());
            return;
        }
        if (jobId <= 0) {
            log.warn("JOB_CHANGED 消息缺少有效 jobId");
            return;
        }
        matchJob(jobId);
    }

    public int matchJob(long jobId) {
        JobPosting job = jobPostingMapper.selectById(jobId);
        if (job == null || !"ONLINE".equals(job.getStatus())) {
            return 0;
        }

        List<SubscriptionRule> rules = subscriptionRuleMapper.selectList(
                Wrappers.<SubscriptionRule>lambdaQuery().eq(SubscriptionRule::getEnabled, true));
        LocalDateTime now = LocalDateTime.now();
        int matched = 0;
        for (SubscriptionRule rule : rules) {
            if (!isDeliverable(rule) || !isNewerThanRule(job, rule) || !matches(rule, job)) {
                continue;
            }
            matched += digestCandidateMapper.insertIgnore(rule.getId(), rule.getUserId(), job.getId(), now);
        }
        log.trace("JOB_CHANGED jobId={} rules={} newCandidates={}", jobId, rules.size(), matched);
        return matched;
    }

    private boolean isDeliverable(SubscriptionRule rule) {
        if (!Boolean.TRUE.equals(rule.getEnabled()) || rule.getUserId() == null) {
            return false;
        }
        if (!StringUtils.hasText(rule.getNotifyChannel()) || !StringUtils.hasText(rule.getNotifyTarget())) {
            return false;
        }
        // 旧示例规则里的占位 Webhook 不参与匹配，避免每次汇总都产生失败投递
        return !rule.getNotifyTarget().toLowerCase(Locale.ROOT).contains("replace-with-your-token");
    }

    private boolean isNewerThanRule(JobPosting job, SubscriptionRule rule) {
        return rule.getCreatedAt() == null || job.getFirstSeenAt() == null
                || !job.getFirstSeenAt().isBefore(rule.getCreatedAt());
    }

    private boolean matches(SubscriptionRule rule, JobPosting job) {
        if (!isUnrestricted(rule.getCompanies())
                && !containsIgnoreCase(rule.getCompanies(), job.getCompanyCode())) {
            return false;
        }
        if (!isUnrestricted(rule.getJobTypes())
                && !containsIgnoreCase(rule.getJobTypes(), job.getJobType())) {
            return false;
        }
        if (!isUnrestricted(rule.getCities())
                && !intersectsIgnoreCase(rule.getCities(), job.getCities())) {
            return false;
        }
        if (!isUnrestricted(rule.getIncludeTags())
                && !intersectsIgnoreCase(rule.getIncludeTags(), job.getTechTags())) {
            return false;
        }
        if (!isUnrestricted(rule.getExcludeWords())) {
            String title = lower(job.getTitle());
            String description = lower(job.getDescription());
            String requirement = lower(job.getRequirement());
            for (String word : rule.getExcludeWords()) {
                if (!StringUtils.hasText(word)) {
                    continue;
                }
                String needle = word.trim().toLowerCase(Locale.ROOT);
                if (title.contains(needle) || description.contains(needle) || requirement.contains(needle)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isUnrestricted(List<String> values) {
        return values == null || values.isEmpty();
    }

    private boolean containsIgnoreCase(List<String> values, String candidate) {
        if (candidate == null) {
            return false;
        }
        return values.stream().anyMatch(value -> value != null && value.equalsIgnoreCase(candidate));
    }

    private boolean intersectsIgnoreCase(List<String> left, List<String> right) {
        if (right == null || right.isEmpty()) {
            return false;
        }
        for (String value : left) {
            for (String candidate : right) {
                if (value != null && candidate != null && value.equalsIgnoreCase(candidate)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
