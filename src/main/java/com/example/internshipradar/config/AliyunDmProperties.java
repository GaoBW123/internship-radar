package com.example.internshipradar.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "aliyun.dm")
public class AliyunDmProperties {

    private String accessKeyId;
    private String accessKeySecret;
    private String endpoint;
    private String accountName;
    private String fromAlias;
}
