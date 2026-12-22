package com.example.internshipradar.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "radar.cache")
public class JobCacheProperties {

    private boolean enabled = true;
    private long l1TtlSeconds = 30;
    private long l2TtlSeconds = 60;
    private long maxEntries = 2000;
}
