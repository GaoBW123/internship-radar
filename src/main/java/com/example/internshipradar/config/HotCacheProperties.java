package com.example.internshipradar.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "radar.hot-cache")
public class HotCacheProperties {

    private long logicalTtlSeconds = 10;
    private long physicalTtlSeconds = 120;
    private long maxEntries = 32;
    private int defaultLimit = 10;
    private int maxLimit = 30;
    private int refreshThreads = 2;
}
