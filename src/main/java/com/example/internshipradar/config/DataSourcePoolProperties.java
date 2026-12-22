package com.example.internshipradar.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "radar.data-pools")
public class DataSourcePoolProperties {

    private Pool webRead = new Pool();
    private Pool crawl = new Pool();
    private Pool matching = new Pool();
    private Pool delivery = new Pool();

    @Data
    public static class Pool {
        private String poolName;
        private int maximumPoolSize = 4;
        private int minimumIdle = 1;
        private long connectionTimeoutMs = 5000;
        private long idleTimeoutMs = 300000;
        private long maxLifetimeMs = 1200000;
        private long validationTimeoutMs = 1000;
        private long leakDetectionThresholdMs = 0;
    }
}
