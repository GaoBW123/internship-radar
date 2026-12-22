package com.example.internshipradar.controller;

import com.example.internshipradar.entity.CrawlRunLog;
import com.example.internshipradar.model.CrawlSourceView;
import com.example.internshipradar.service.JobCrawlService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/crawl")
@RequiredArgsConstructor
public class CrawlController {

    private final JobCrawlService jobCrawlService;

    @PostMapping("/all")
    public List<CrawlRunLog> crawlAll() {
        return jobCrawlService.crawlAll("MANUAL");
    }

    @GetMapping("/sources")
    public List<CrawlSourceView> sources() {
        return jobCrawlService.crawlSources();
    }

    @PostMapping("/{companyCode}")
    public ResponseEntity<Object> crawl(@PathVariable String companyCode) {
        try {
            return ResponseEntity.ok(jobCrawlService.crawlCompany(companyCode, "MANUAL"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
