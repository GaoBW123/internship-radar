package com.example.internshipradar.normalizer;

import com.example.internshipradar.model.RawJobDTO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobNormalizerTest {

    private final JobNormalizer normalizer = new JobNormalizer();

    @Test
    void englishKeywordsUseWordBoundary() {
        assertFalse(normalizer.isComputerRelated(job("Sales Trainee", "综合")));
        assertFalse(normalizer.isComputerRelated(job("品牌内容营销实习生（AIGC方向）", "内容")));
        assertTrue(normalizer.isComputerRelated(job("Java开发工程师", "技术")));
        assertTrue(normalizer.isComputerRelated(job("Agent研发实习生", "技术")));
    }

    @Test
    void normalizeCitiesSplitsAndRemovesShiSuffix() {
        assertEquals(List.of("北京", "上海"), normalizer.normalizeCities("北京市/上海市"));
        assertEquals(List.of("未知"), normalizer.normalizeCities(" "));
    }

    @Test
    void contentHashDoesNotDependOnCityOrder() {
        RawJobDTO raw = job("后端开发实习生", "技术");
        String hash1 = normalizer.computeContentHash(raw, List.of("北京", "上海"));
        String hash2 = normalizer.computeContentHash(raw, List.of("上海", "北京"));
        assertEquals(hash1, hash2);
    }

    private RawJobDTO job(String title, String category) {
        return new RawJobDTO(
                "BAIDU", "test-id", title, "", "CAMPUS", category,
                "北京市", "岗位职责", "任职要求", "https://example.com", null
        );
    }
}
