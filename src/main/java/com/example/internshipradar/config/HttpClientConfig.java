package com.example.internshipradar.config;


import okhttp3.ConnectionPool;
import okhttp3.OkHttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

@Configuration
public class HttpClientConfig {

    @Bean
    public OkHttpClient okHttpClient(CrawlProperties props) {
        return new OkHttpClient.Builder()
                .connectTimeout(props.getConnectTimeoutSec(), TimeUnit.SECONDS)
                .readTimeout(props.getReadTimeoutSec(), TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .connectionPool(new ConnectionPool(10, 5, TimeUnit.MINUTES))
                // 允许 OkHttp 重试已失效的复用连接；HTTP 业务失败仍由适配器显式识别并记录
                .retryOnConnectionFailure(true)
                .build();
    }
}
