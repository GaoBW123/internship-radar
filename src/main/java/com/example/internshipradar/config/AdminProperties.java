package com.example.internshipradar.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "radar.admin")
public class AdminProperties {

    /** 管理 API 共享 token，非空时要求请求头 X-Admin-Token 匹配 */
    private String token;
}
