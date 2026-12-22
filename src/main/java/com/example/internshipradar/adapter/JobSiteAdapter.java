package com.example.internshipradar.adapter;

import com.example.internshipradar.model.RawJobDTO;

import java.util.List;

public interface JobSiteAdapter {
    String companyCode();
    List<RawJobDTO> fetchJobs();

    default boolean enabled() {
        return true;
    }

    default String disabledReason() {
        return "";
    }
}
