package com.example.internshipradar.model;

import com.example.internshipradar.entity.JobPosting;

import java.time.LocalDateTime;
import java.util.List;

public record HotJobPage(
        List<JobPosting> items,
        LocalDateTime generatedAt
) {
}
