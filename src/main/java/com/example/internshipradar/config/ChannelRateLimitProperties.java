package com.example.internshipradar.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Data
@Component
@ConfigurationProperties(prefix = "radar.rate-limit")
public class ChannelRateLimitProperties {

    private boolean enabled = true;
    private long defaultQps = 20;
    private double burstMultiplier = 2.0;
    private long bucketTtlSeconds = 120;
    private Map<String, Long> channelQps = new LinkedHashMap<>();
}
