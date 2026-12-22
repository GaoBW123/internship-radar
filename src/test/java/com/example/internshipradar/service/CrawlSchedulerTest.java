package com.example.internshipradar.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CrawlSchedulerTest {

    @Mock
    private JobCrawlService jobCrawlService;

    @Test
    void runScheduledCrawlUsesScheduledTriggerType() {
        when(jobCrawlService.crawlAll("SCHEDULED")).thenReturn(List.of());
        CrawlScheduler scheduler = new CrawlScheduler(jobCrawlService);

        assertDoesNotThrow(scheduler::runScheduledCrawl);

        verify(jobCrawlService).crawlAll("SCHEDULED");
    }

    @Test
    void scheduledMethodDeclaresCronAndZone() throws NoSuchMethodException {
        Scheduled scheduled = CrawlScheduler.class
                .getMethod("runScheduledCrawl")
                .getAnnotation(Scheduled.class);

        assertNotNull(scheduled);
        assertEquals("${radar.crawl.schedule.cron:0 */15 6-23 * * *}", scheduled.cron());
        assertEquals("${radar.crawl.schedule.zone:Asia/Shanghai}", scheduled.zone());
    }
}
