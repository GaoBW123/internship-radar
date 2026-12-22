package com.example.internshipradar.model;

import com.example.internshipradar.entity.CrawlRunLog;

import java.util.List;

public record CrawlRunPage(
        List<CrawlRunLog> items,
        long total
) {
}
