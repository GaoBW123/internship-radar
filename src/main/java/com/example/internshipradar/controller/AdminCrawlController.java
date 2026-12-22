package com.example.internshipradar.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.entity.CrawlRunLog;
import com.example.internshipradar.mapper.CrawlRunLogMapper;
import com.example.internshipradar.model.CrawlRunPage;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/crawl-runs")
@RequiredArgsConstructor
public class AdminCrawlController {

    private final CrawlRunLogMapper crawlRunLogMapper;

    @GetMapping
    public CrawlRunPage recent(@RequestParam(defaultValue = "100") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        List<CrawlRunLog> items = crawlRunLogMapper.selectList(
                Wrappers.<CrawlRunLog>lambdaQuery()
                        .orderByDesc(CrawlRunLog::getStartedAt)
                        .orderByDesc(CrawlRunLog::getId)
                        .last("LIMIT " + safeLimit)
        );
        long total = crawlRunLogMapper.selectCount(Wrappers.<CrawlRunLog>lambdaQuery());
        return new CrawlRunPage(items, total);
    }
}
