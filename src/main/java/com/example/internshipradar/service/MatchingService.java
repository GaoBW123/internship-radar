package com.example.internshipradar.service;

import com.example.internshipradar.entity.JobPosting;
import com.example.internshipradar.entity.DigestCandidate;
import com.example.internshipradar.entity.SubscriptionRule;
import com.example.internshipradar.config.WorkloadContext;
import com.example.internshipradar.config.WorkloadPool;
import com.example.internshipradar.mapper.DigestCandidateMapper;
import com.example.internshipradar.mapper.JobPostingMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.roaringbitmap.RoaringBitmap;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class MatchingService {

    private final ObjectMapper objectMapper;
    private final JobPostingMapper jobPostingMapper;
    private final DigestCandidateMapper digestCandidateMapper;
    private final RuleIndexService ruleIndexService;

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
        return WorkloadContext.call(WorkloadPool.MATCHING, () -> matchJobInternal(jobId));
    }

    private int matchJobInternal(long jobId) {
        JobPosting job = jobPostingMapper.selectById(jobId);
        if (job == null || !"ONLINE".equals(job.getStatus())) {
            return 0;
        }

        RuleIndexSnapshot snapshot = ruleIndexService.snapshot();
        RoaringBitmap candidates = snapshot.candidatesFor(job);
        if (candidates.isEmpty()) {
            log.trace("JOB_CHANGED jobId={} indexVersion={} candidates=0", jobId, snapshot.getVersion());
            return 0;
        }

        LocalDateTime now = LocalDateTime.now();
        List<DigestCandidate> toInsert = new ArrayList<>();
        var iterator = candidates.getIntIterator();
        while (iterator.hasNext()) {
            int ruleId = iterator.next();
            SubscriptionRule rule = snapshot.getRulesById().get(ruleId);
            if (rule == null || !isNewerThanRule(job, rule) || !passesExcludeWords(rule, job)) {
                continue;
            }
            DigestCandidate candidate = new DigestCandidate();
            candidate.setRuleId(ruleId);
            candidate.setUserId(rule.getUserId());
            candidate.setJobId(job.getId());
            candidate.setMatchedAt(now);
            toInsert.add(candidate);
        }
        int inserted = toInsert.isEmpty() ? 0 : digestCandidateMapper.insertIgnoreBatch(toInsert);
        log.trace("JOB_CHANGED jobId={} indexVersion={} candidates={} batchRows={} inserted={}",
                jobId, snapshot.getVersion(), candidates.getCardinality(), toInsert.size(), inserted);
        return inserted;
    }

    private boolean isNewerThanRule(JobPosting job, SubscriptionRule rule) {
        return rule.getCreatedAt() == null || job.getFirstSeenAt() == null
                || !job.getFirstSeenAt().isBefore(rule.getCreatedAt());
    }

    private boolean passesExcludeWords(SubscriptionRule rule, JobPosting job) {
        List<String> excludeWords = rule.getExcludeWords();
        if (excludeWords == null || excludeWords.isEmpty()) {
            return true;
        }
        String title = lower(job.getTitle());
        String description = lower(job.getDescription());
        String requirement = lower(job.getRequirement());
        for (String word : excludeWords) {
            if (!StringUtils.hasText(word)) {
                continue;
            }
            String needle = word.trim().toLowerCase(Locale.ROOT);
            if (title.contains(needle) || description.contains(needle) || requirement.contains(needle)) {
                return false;
            }
        }
        return true;
    }

    private String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
