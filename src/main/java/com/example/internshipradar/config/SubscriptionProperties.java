package com.example.internshipradar.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "radar.subscription")
public class SubscriptionProperties {

    /** 前端站点地址，用于生成确认 / 管理链接，不带 # */
    private String publicBaseUrl = "http://127.0.0.1:5173";

    /** 待确认链接有效期（分钟） */
    private long confirmTokenTtlMinutes = 2880;
}
