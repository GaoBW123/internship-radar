package com.example.internshipradar.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.config.MessagingNames;
import com.example.internshipradar.config.WorkloadContext;
import com.example.internshipradar.config.WorkloadPool;
import com.example.internshipradar.entity.DeliveryRecord;
import com.example.internshipradar.entity.DigestCandidate;
import com.example.internshipradar.entity.JobPosting;
import com.example.internshipradar.entity.SubscriptionRule;
import com.example.internshipradar.mapper.DeliveryRecordMapper;
import com.example.internshipradar.mapper.DigestCandidateMapper;
import com.example.internshipradar.mapper.JobPostingMapper;
import com.example.internshipradar.mapper.SubscriptionRuleMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DigestDispatchService {

    private static final DateTimeFormatter SLOT_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmm");

    private final DigestCandidateMapper digestCandidateMapper;
    private final SubscriptionRuleMapper subscriptionRuleMapper;
    private final JobPostingMapper jobPostingMapper;
    private final DeliveryRecordMapper deliveryRecordMapper;
    private final OutboxWriter outboxWriter;
    private final TransactionTemplate transactionTemplate;
    private final Object dispatchLock = new Object();

    public int dispatchPending(Integer onlyRuleId) {
        synchronized (dispatchLock) {
            Integer result = WorkloadContext.call(WorkloadPool.DELIVERY,
                    () -> transactionTemplate.execute(status -> dispatchInternal(onlyRuleId)));
            return result == null ? 0 : result;
        }
    }

    private int dispatchInternal(Integer onlyRuleId) {
        LocalDateTime now = LocalDateTime.now();
        String slot = now.format(SLOT_FORMAT);
        List<SubscriptionRule> activeRules = subscriptionRuleMapper.selectList(
                Wrappers.<SubscriptionRule>lambdaQuery().eq(SubscriptionRule::getEnabled, true));
        Map<Integer, SubscriptionRule> activeById = activeRules.stream()
                .collect(Collectors.toMap(SubscriptionRule::getId, rule -> rule, (first, second) -> first));
        if (onlyRuleId != null) {
            activeById.keySet().retainAll(Set.of(onlyRuleId));
        }

        LambdaQueryWrapper<DigestCandidate> query = Wrappers.<DigestCandidate>lambdaQuery()
                .eq(DigestCandidate::getStatus, "PENDING")
                .orderByAsc(DigestCandidate::getRuleId)
                .orderByAsc(DigestCandidate::getId);
        if (onlyRuleId != null) {
            query.eq(DigestCandidate::getRuleId, onlyRuleId);
        }
        List<DigestCandidate> candidates = digestCandidateMapper.selectList(query);
        if (candidates.isEmpty()) {
            return 0;
        }
        Map<Integer, List<DigestCandidate>> grouped = candidates.stream()
                .collect(Collectors.groupingBy(DigestCandidate::getRuleId, LinkedHashMap::new,
                        Collectors.toList()));

        int deliveryCount = 0;
        for (Map.Entry<Integer, List<DigestCandidate>> entry : grouped.entrySet()) {
            SubscriptionRule rule = activeById.get(entry.getKey());
            if (rule == null || !isDeliverable(rule)) {
                continue;
            }
            List<DigestCandidate> group = entry.getValue();
            List<Long> jobIds = group.stream().map(DigestCandidate::getJobId).distinct().toList();
            Map<Long, JobPosting> jobById = new LinkedHashMap<>();
            for (JobPosting job : jobPostingMapper.selectBatchIds(jobIds)) {
                jobById.put(job.getId(), job);
            }

            List<DigestCandidate> validCandidates = new ArrayList<>();
            List<Long> offlineCandidateIds = new ArrayList<>();
            List<JobPosting> onlineJobs = new ArrayList<>();
            for (DigestCandidate candidate : group) {
                JobPosting job = jobById.get(candidate.getJobId());
                if (job != null && "ONLINE".equals(job.getStatus())) {
                    validCandidates.add(candidate);
                    onlineJobs.add(job);
                } else {
                    offlineCandidateIds.add(candidate.getId());
                }
            }
            if (!offlineCandidateIds.isEmpty()) {
                digestCandidateMapper.deleteByIds(offlineCandidateIds);
            }
            if (onlineJobs.isEmpty()) {
                continue;
            }
            onlineJobs.sort(Comparator
                    .comparing(JobPosting::getFirstSeenAt,
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(JobPosting::getId, Comparator.reverseOrder()));

            String idempotencyKey = "u" + rule.getUserId() + ":r" + rule.getId() + ":b" + slot;
            Long existing = deliveryRecordMapper.selectCount(
                    Wrappers.<DeliveryRecord>lambdaQuery()
                            .eq(DeliveryRecord::getIdempotencyKey, idempotencyKey));
            if (existing != null && existing > 0) {
                log.info("汇总批次已存在，跳过: ruleId={}, key={}", rule.getId(), idempotencyKey);
                continue;
            }

            DeliveryRecord delivery = new DeliveryRecord();
            delivery.setIdempotencyKey(idempotencyKey);
            delivery.setUserId(rule.getUserId());
            delivery.setRuleId(rule.getId());
            delivery.setJobIds(onlineJobs.stream().map(JobPosting::getId).toList());
            delivery.setChannel(rule.getNotifyChannel());
            delivery.setNotifyTarget(rule.getNotifyTarget());
            delivery.setPayloadSummary(onlineJobs.size() + " 个新岗位汇总");
            delivery.setStatus("PENDING");
            delivery.setRetryCount(0);
            delivery.setErrorMsg("");
            delivery.setCreatedAt(now);
            delivery.setUpdatedAt(now);
            deliveryRecordMapper.insert(delivery);

            List<Long> candidateIds = validCandidates.stream().map(DigestCandidate::getId).toList();
            digestCandidateMapper.update(null,
                    Wrappers.<DigestCandidate>lambdaUpdate()
                            .in(DigestCandidate::getId, candidateIds)
                            .set(DigestCandidate::getStatus, "DISPATCHED")
                            .set(DigestCandidate::getDeliveryId, delivery.getId()));

            outboxWriter.append("NOTIFY_DISPATCH", MessagingNames.NOTIFY_EXCHANGE,
                    MessagingNames.NOTIFY_ROUTING_KEY, Map.of("deliveryId", delivery.getId()));
            deliveryCount++;
            log.info("生成汇总批次: ruleId={}, deliveryId={}, jobs={}",
                    rule.getId(), delivery.getId(), onlineJobs.size());
        }
        return deliveryCount;
    }

    private boolean isDeliverable(SubscriptionRule rule) {
        if (rule.getUserId() == null || !StringUtils.hasText(rule.getNotifyChannel())
                || !StringUtils.hasText(rule.getNotifyTarget())) {
            return false;
        }
        return !rule.getNotifyTarget().contains("replace-with-your-token");
    }
}
