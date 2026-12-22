package com.example.internshipradar.model;

import java.time.LocalDateTime;

public record RawJobDTO(
        String companyCode,      // BAIDU / NETEASE / ALIBABA / KUAISHOU / XIAOHONGSHU / MEITUAN / BILIBILI
        String externalJobId,    // 官网原始ID
        String title,
        String department,
        String jobType,          // INTERN / CAMPUS
        String category,         // 官网原始类别（如 技术/研发）
        String rawCity,          // 官网原始城市串（如 "北京市/上海市"）
        String description,
        String requirement,
        String applyUrl,
        LocalDateTime publishTime
) {}
