package com.example.internshipradar.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.adapter.JobSiteAdapter;
import com.example.internshipradar.config.CrawlProperties;
import com.example.internshipradar.config.WorkloadContext;
import com.example.internshipradar.config.WorkloadPool;
import com.example.internshipradar.entity.CrawlRunLog;
import com.example.internshipradar.model.CrawlSourceView;
import com.example.internshipradar.entity.JobPosting;
import com.example.internshipradar.entity.OutboxMessage;
import com.example.internshipradar.mapper.CrawlRunLogMapper;
import com.example.internshipradar.mapper.JobPostingMapper;
import com.example.internshipradar.mapper.OutboxMessageMapper;
import com.example.internshipradar.model.CrawlException;
import com.example.internshipradar.model.RawJobDTO;
import com.example.internshipradar.normalizer.JobNormalizer;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobCrawlService {

    private final List<JobSiteAdapter> adapters;
    private final JobNormalizer normalizer;
    private final JobPostingMapper jobPostingMapper;
    private final CrawlRunLogMapper crawlRunLogMapper;
    private final OutboxMessageMapper outboxMessageMapper;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final CrawlProperties props;
    private final JobPageCacheService jobPageCacheService;
    private final ConcurrentHashMap<String, ReentrantLock> crawlSourceLocks = new ConcurrentHashMap<>();
    private final ReentrantLock crawlAllLock = new ReentrantLock();
    private ExecutorService crawlExecutor;

    @PostConstruct
    void initializeCrawlExecutor() {
        int concurrency = Math.max(1, Math.min(8, props.getConcurrency()));
        for (JobSiteAdapter adapter : adapters) {
            crawlSourceLocks.put(adapter.companyCode().toUpperCase(Locale.ROOT), new ReentrantLock());
        }
        crawlExecutor = Executors.newFixedThreadPool(concurrency, runnable -> {
            Thread thread = new Thread(runnable, "crawl-source");
            thread.setDaemon(true);
            return thread;
        });
        log.info("Crawl executor initialized: concurrency={}", concurrency);
    }

    @PreDestroy
    void shutdownCrawlExecutor() {
        if (crawlExecutor != null) {
            crawlExecutor.shutdownNow();
        }
    }

    public List<CrawlRunLog> crawlAll(String triggerType) {
        crawlAllLock.lock();
        try {
            List<JobSiteAdapter> enabledAdapters = new ArrayList<>();
            for (JobSiteAdapter adapter : adapters) {
                if (!adapter.enabled()) {
                    log.info("Crawl skip disabled source company={}", adapter.companyCode());
                    continue;
                }
                enabledAdapters.add(adapter);
            }
            if (enabledAdapters.isEmpty()) {
                return List.of();
            }
            List<Future<CrawlRunLog>> futures = new ArrayList<>();
            for (JobSiteAdapter adapter : enabledAdapters) {
                futures.add(crawlExecutor.submit(() -> crawlCompany(adapter.companyCode(), triggerType)));
            }
            List<CrawlRunLog> logs = new ArrayList<>();
            for (Future<CrawlRunLog> future : futures) {
                try {
                    logs.add(future.get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    log.warn("Crawl wait interrupted");
                } catch (ExecutionException exception) {
                    log.error("Crawl source failed unexpectedly", exception.getCause());
                }
            }
            return logs;
        } finally {
            crawlAllLock.unlock();
        }
    }

    public List<CrawlSourceView> crawlSources() {
        return adapters.stream()
                .map(adapter -> new CrawlSourceView(
                        adapter.companyCode(), adapter.enabled(), adapter.disabledReason()))
                .toList();
    }

    public CrawlRunLog crawlCompany(String companyCode, String triggerType) {
        String normalized = companyCode == null ? "" : companyCode.toUpperCase(Locale.ROOT);
        ReentrantLock lock = crawlSourceLocks.get(normalized);
        if (lock == null) {
            throw new IllegalArgumentException("Unknown company: " + companyCode);
        }
        lock.lock();
        try {
            return WorkloadContext.call(WorkloadPool.CRAWL, () -> doCrawlCompany(companyCode, triggerType));
        } finally {
            lock.unlock();
        }
    }

    private CrawlRunLog doCrawlCompany(String companyCode, String triggerType) {
        JobSiteAdapter adapter = adapters.stream()
                .filter(a -> a.companyCode().equalsIgnoreCase(companyCode))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown company: " + companyCode));

        LocalDateTime startedAt = LocalDateTime.now();
        CrawlRunLog runLog = new CrawlRunLog();
        runLog.setCompanyCode(adapter.companyCode());
        runLog.setTriggerType(triggerType);
        runLog.setStatus("RUNNING");
        runLog.setStartedAt(startedAt);
        crawlRunLogMapper.insert(runLog);

        long t0 = System.currentTimeMillis();
        try {
            log.info("Crawl start company={} trigger={}", adapter.companyCode(), triggerType);
            // 1. 事务外执行网络采集（避免慢 HTTP 占住数据库连接）
            List<RawJobDTO> rawJobs = adapter.fetchJobs();
            runLog.setFetchedCount(rawJobs.size());

            // 2. 官网已按职位类别筛选；默认不再做本地关键词二次过滤，只按 externalJobId 去重
            Map<String, RawJobDTO> acceptedJobs = new LinkedHashMap<>();
            for (RawJobDTO raw : rawJobs) {
                if (props.isLocalComputerFilterEnabled() && !normalizer.isComputerRelated(raw)) {
                    continue;
                }
                acceptedJobs.putIfAbsent(raw.externalJobId(), raw);
            }

            // 3. 短事务内完成状态机落库 + 本地消息表写入
            CrawlStats stats = transactionTemplate.execute(
                    status -> reconcileInTransaction(adapter.companyCode(), acceptedJobs, startedAt)
            );
            if (stats == null) {
                throw new IllegalStateException("Crawl transaction returned null");
            }
            try {
                jobPageCacheService.invalidateAll();
            } catch (Exception exception) {
                log.warn("岗位列表缓存失效失败，继续等待 TTL 兜底: {}", exception.getMessage());
            }

            runLog.setStatus("SUCCESS");
            runLog.setInsertedCount(stats.inserted());
            runLog.setUpdatedCount(stats.updated());
            runLog.setOfflinedCount(stats.offlined());
            log.info("Crawl success company={} fetched={} accepted={} inserted={} updated={} offlined={} durationMs={}",
                    adapter.companyCode(), rawJobs.size(), acceptedJobs.size(), stats.inserted(), stats.updated(),
                    stats.offlined(), System.currentTimeMillis() - t0);
        } catch (CrawlException e) {
            runLog.setStatus("FAILED");
            runLog.setErrorCode(e.getErrorCode());
            runLog.setErrorMsg(truncate(e.getMessage(), 900));
            log.warn("Crawl failed company={} code={} message={}",
                    adapter.companyCode(), e.getErrorCode(), e.getMessage());
        } catch (Exception e) {
            runLog.setStatus("FAILED");
            runLog.setErrorCode("INTERNAL_ERROR");
            runLog.setErrorMsg(truncate(e.getMessage(), 900));
            log.error("Crawl failed company={} unexpected error", adapter.companyCode(), e);
        } finally {
            runLog.setDurationMs((int) (System.currentTimeMillis() - t0));
            runLog.setFinishedAt(LocalDateTime.now());
            crawlRunLogMapper.updateById(runLog);
        }
        return runLog;
    }

    private CrawlStats reconcileInTransaction(String companyCode,
                                              Map<String, RawJobDTO> acceptedJobs,
                                              LocalDateTime seenAt) {
        // 加载该公司当前所有已有岗位，避免循环查库 N+1
        List<JobPosting> existingList = jobPostingMapper.selectList(
                Wrappers.<JobPosting>lambdaQuery().eq(JobPosting::getCompanyCode, companyCode)
        );
        Map<String, JobPosting> existingMap = existingList.stream()
                .collect(Collectors.toMap(JobPosting::getExternalJobId, Function.identity()));
        long previousOnlineCount = existingList.stream()
                .filter(j -> "ONLINE".equals(j.getStatus())).count();

        int inserted = 0, updated = 0, offlined = 0;

        for (RawJobDTO raw : acceptedJobs.values()) {
            List<String> cities = normalizer.normalizeCities(raw.rawCity());
            List<String> tags = normalizer.extractTechTags(raw);
            String newHash = normalizer.computeContentHash(raw, cities);

            JobPosting old = existingMap.get(raw.externalJobId());
            if (old == null) {
                JobPosting entity = buildNewEntity(raw, cities, tags, newHash, seenAt);
                jobPostingMapper.insert(entity);
                writeOutboxEvent(entity, "CREATED");
                inserted++;
            } else if (!newHash.equals(old.getContentHash()) || !"ONLINE".equals(old.getStatus())) {
                updateEntityContent(old, raw, cities, tags, newHash, seenAt);
                jobPostingMapper.updateById(old);
                writeOutboxEvent(old, "UPDATED");
                updated++;
            } else {
                // 指纹未变：仅刷新探测时间与清零漏探计数，不发 MQ 事件
                var update = Wrappers.<JobPosting>lambdaUpdate()
                        .eq(JobPosting::getId, old.getId())
                        .set(JobPosting::getLastSeenAt, seenAt)
                        .set(JobPosting::getMissCount, 0);
                // 部门不属于内容指纹，源站补齐部门时顺手刷新（源站返回空时不覆盖已有值）
                String rawDepartment = raw.department();
                if (rawDepartment != null && !rawDepartment.isBlank()
                        && !rawDepartment.equals(old.getDepartment())) {
                    update.set(JobPosting::getDepartment, rawDepartment);
                }
                jobPostingMapper.update(null, update);
            }
        }

        // 防反爬误删红线：本次有效抓取量达标才推进未出现岗位的 miss_count
        boolean safeToMarkMiss = previousOnlineCount == 0
                || acceptedJobs.size() >= Math.ceil(previousOnlineCount * props.getSafeOfflineRatio());

        if (safeToMarkMiss) {
            for (JobPosting old : existingList) {
                if ("ONLINE".equals(old.getStatus()) && !acceptedJobs.containsKey(old.getExternalJobId())) {
                    int nextMiss = old.getMissCount() + 1;
                    boolean shouldOffline = nextMiss >= props.getMissOfflineThreshold();
                    jobPostingMapper.update(null, Wrappers.<JobPosting>lambdaUpdate()
                            .eq(JobPosting::getId, old.getId())
                            .set(JobPosting::getMissCount, nextMiss)
                            .set(shouldOffline, JobPosting::getStatus, "OFFLINE"));
                    if (shouldOffline) offlined++;
                }
            }
        }
        return new CrawlStats(inserted, updated, offlined);
    }

    private JobPosting buildNewEntity(RawJobDTO raw, List<String> cities, List<String> tags,
                                      String newHash, LocalDateTime seenAt) {
        JobPosting entity = new JobPosting();
        applyRawFields(entity, raw, cities, tags, newHash);
        entity.setStatus("ONLINE");
        entity.setFirstSeenAt(seenAt);
        entity.setLastSeenAt(seenAt);
        entity.setMissCount(0);
        return entity;
    }

    private void updateEntityContent(JobPosting old, RawJobDTO raw, List<String> cities, List<String> tags,
                                     String newHash, LocalDateTime seenAt) {
        applyRawFields(old, raw, cities, tags, newHash);
        old.setStatus("ONLINE");
        old.setLastSeenAt(seenAt);
        old.setMissCount(0);
    }

    private void applyRawFields(JobPosting target, RawJobDTO raw, List<String> cities, List<String> tags,
                                String newHash) {
        target.setCompanyCode(raw.companyCode());
        target.setExternalJobId(raw.externalJobId());
        target.setTitle(raw.title());
        String department = raw.department();
        if ((department == null || department.isBlank())
                && target.getDepartment() != null && !target.getDepartment().isBlank()) {
            department = target.getDepartment();
        }
        target.setDepartment(department == null ? "" : department);
        target.setJobType(raw.jobType());
        target.setCategory(raw.category());
        target.setCityDisplay(String.join(",", cities));
        target.setCities(cities);
        target.setTechTags(tags);
        target.setDescription(raw.description());
        target.setRequirement(raw.requirement());
        target.setApplyUrl(raw.applyUrl());
        target.setPublishTime(raw.publishTime());
        target.setContentHash(newHash);
    }

    private void writeOutboxEvent(JobPosting job, String changeAction) {
        OutboxMessage msg = new OutboxMessage();
        msg.setEventId(UUID.randomUUID().toString().replace("-", ""));
        msg.setEventType("JOB_CHANGED");
        msg.setExchangeName("radar.job.exchange");
        msg.setRoutingKey("job.changed");
        msg.setStatus("NEW");
        msg.setNextRetryAt(LocalDateTime.now());
        try {
            msg.setPayload(objectMapper.writeValueAsString(Map.of(
                    "jobId", job.getId(),
                    "companyCode", job.getCompanyCode(),
                    "contentHash", job.getContentHash(),
                    "action", changeAction
            )));
        } catch (JacksonException e) {
            throw new IllegalStateException("Serialize outbox payload failed", e);
        }
        outboxMessageMapper.insert(msg);
    }

    private String truncate(String value, int maxLength) {
        if (value == null) return "";
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private record CrawlStats(int inserted, int updated, int offlined) {
    }
}
