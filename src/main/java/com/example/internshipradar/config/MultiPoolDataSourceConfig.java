package com.example.internshipradar.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.Map;

@Configuration
public class MultiPoolDataSourceConfig {

    private final String jdbcUrl;
    private final String username;
    private final String password;
    private final String driverClassName;
    private final DataSourcePoolProperties properties;

    public MultiPoolDataSourceConfig(
            @Value("${spring.datasource.url}") String jdbcUrl,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password:}") String password,
            @Value("${spring.datasource.driver-class-name:com.mysql.cj.jdbc.Driver}") String driverClassName,
            DataSourcePoolProperties properties) {
        this.jdbcUrl = jdbcUrl;
        this.username = username;
        this.password = password;
        this.driverClassName = driverClassName;
        this.properties = properties;
    }

    @Bean(name = "webReadDataSource")
    public HikariDataSource webReadDataSource() {
        return create(properties.getWebRead(), "RadarWebReadPool");
    }

    @Bean(name = "crawlDataSource")
    public HikariDataSource crawlDataSource() {
        return create(properties.getCrawl(), "RadarCrawlPool");
    }

    @Bean(name = "matchingDataSource")
    public HikariDataSource matchingDataSource() {
        return create(properties.getMatching(), "RadarMatchingPool");
    }

    @Bean(name = "deliveryDataSource")
    public HikariDataSource deliveryDataSource() {
        return create(properties.getDelivery(), "RadarDeliveryPool");
    }

    @Bean(name = "dataSource")
    @Primary
    public DataSource dataSource(
            @Qualifier("webReadDataSource") HikariDataSource webRead,
            @Qualifier("crawlDataSource") HikariDataSource crawl,
            @Qualifier("matchingDataSource") HikariDataSource matching,
            @Qualifier("deliveryDataSource") HikariDataSource delivery) {
        Map<Object, Object> targets = new HashMap<>();
        targets.put(WorkloadPool.WEB_READ, webRead);
        targets.put(WorkloadPool.CRAWL, crawl);
        targets.put(WorkloadPool.MATCHING, matching);
        targets.put(WorkloadPool.DELIVERY, delivery);
        WorkloadRoutingDataSource routing = new WorkloadRoutingDataSource();
        routing.setTargetDataSources(targets);
        routing.setDefaultTargetDataSource(webRead);
        routing.afterPropertiesSet();
        return routing;
    }

    private HikariDataSource create(DataSourcePoolProperties.Pool pool, String defaultName) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbcUrl);
        config.setUsername(username);
        config.setPassword(password);
        config.setDriverClassName(driverClassName);
        config.setPoolName(pool.getPoolName() == null || pool.getPoolName().isBlank()
                ? defaultName : pool.getPoolName());
        config.setMaximumPoolSize(Math.max(1, pool.getMaximumPoolSize()));
        config.setMinimumIdle(Math.max(0, Math.min(pool.getMinimumIdle(), pool.getMaximumPoolSize())));
        config.setConnectionTimeout(Math.max(250, pool.getConnectionTimeoutMs()));
        config.setIdleTimeout(Math.max(0, pool.getIdleTimeoutMs()));
        config.setMaxLifetime(Math.max(30000, pool.getMaxLifetimeMs()));
        config.setValidationTimeout(Math.max(250, pool.getValidationTimeoutMs()));
        if (pool.getLeakDetectionThresholdMs() > 0) {
            config.setLeakDetectionThreshold(pool.getLeakDetectionThresholdMs());
        }
        return new HikariDataSource(config);
    }
}
