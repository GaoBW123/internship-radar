package com.example.internshipradar.service;

import com.example.internshipradar.entity.CrawlRunLog;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "radar.crawl.schedule", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class CrawlScheduler {

    private final JobCrawlService jobCrawlService;

    @Scheduled(cron = "${radar.crawl.schedule.cron:0 */15 6-23 * * *}",
            zone = "${radar.crawl.schedule.zone:Asia/Shanghai}")
    public void runScheduledCrawl() {
        long startedAt = System.currentTimeMillis();
        try {
            log.info("定时采集触发");
            List<CrawlRunLog> logs = jobCrawlService.crawlAll("SCHEDULED");
            long success = logs.stream().filter(item -> "SUCCESS".equals(item.getStatus())).count();
            log.info("定时采集完成: runs={}, success={}, failed={}, durationMs={}",
                    logs.size(), success, logs.size() - success, System.currentTimeMillis() - startedAt);
        } catch (Exception exception) {
            log.error("定时采集异常", exception);
        }
    }
}
