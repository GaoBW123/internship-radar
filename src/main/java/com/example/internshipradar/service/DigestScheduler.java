package com.example.internshipradar.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DigestScheduler {

    private final DigestDispatchService digestDispatchService;

    @Scheduled(cron = "${radar.digest.cron}", zone = "${radar.digest.zone}")
    public void runScheduledDigest() {
        int count = digestDispatchService.dispatchPending(null);
        if (count > 0) {
            log.info("定时汇总完成: 生成 {} 个投递批次", count);
        }
    }
}
