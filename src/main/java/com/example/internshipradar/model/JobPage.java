package com.example.internshipradar.model;

import com.example.internshipradar.entity.JobPosting;

import java.util.List;

public record JobPage(List<JobPosting> items, Long nextCursor, boolean hasMore) {
}
