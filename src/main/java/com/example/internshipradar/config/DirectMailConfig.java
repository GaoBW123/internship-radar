package com.example.internshipradar.config;

import com.aliyun.dm20151123.Client;
import com.aliyun.teaopenapi.models.Config;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class DirectMailConfig {

    private final AliyunDmProperties properties;

    @Bean
    public Client directMailClient() throws Exception {
        Config config = new Config()
                .setAccessKeyId(properties.getAccessKeyId())
                .setAccessKeySecret(properties.getAccessKeySecret())
                .setEndpoint(properties.getEndpoint())
                .setProtocol("https")
                .setConnectTimeout(5000)
                .setReadTimeout(10000);
        return new Client(config);
    }
}
