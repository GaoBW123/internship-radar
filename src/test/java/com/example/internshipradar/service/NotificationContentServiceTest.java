package com.example.internshipradar.service;

import com.example.internshipradar.entity.JobPosting;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationContentServiceTest {

    private final NotificationContentService service = new NotificationContentService();

    @Test
    void digestHtmlContainsMainSiteAndManageLink() {
        JobPosting job = new JobPosting();
        job.setTitle("Java 实习");
        job.setCompanyCode("BAIDU");
        job.setJobType("INTERN");
        job.setCityDisplay("北京");
        job.setTechTags(List.of("java"));
        job.setApplyUrl("https://example.com/job");

        String html = service.buildDigestHtml(
                "后端实习", List.of(job),
                "https://radar.example.com/#/subscribe/manage?token=t",
                "https://radar.example.com");

        assertThat(html)
                .contains("Java 实习")
                .contains("https://radar.example.com")
                .contains("https://radar.example.com/#/subscribe/manage?token=t")
                .contains("查看更多岗位请访问主站");
    }
}
