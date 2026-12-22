package com.example.internshipradar.controller;

import com.example.internshipradar.model.JobPage;
import com.example.internshipradar.model.HotJobPage;
import com.example.internshipradar.service.JobQueryService;
import com.example.internshipradar.service.HotJobCacheService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/jobs")
@RequiredArgsConstructor
public class JobController {

    private final JobQueryService jobQueryService;
    private final HotJobCacheService hotJobCacheService;

    @GetMapping("/hot")
    public HotJobPage hot(@RequestParam(required = false) Integer limit) {
        return hotJobCacheService.getHot(limit);
    }

    @GetMapping
    public JobPage list(
            @RequestParam(required = false) String companyCode,
            @RequestParam(required = false) String jobType,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false, defaultValue = "ONLINE") String status,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int size) {
        return jobQueryService.query(companyCode, jobType, city, keyword, status, cursor, size);
    }
}
