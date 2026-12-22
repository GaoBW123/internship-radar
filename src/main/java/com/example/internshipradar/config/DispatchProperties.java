package com.example.internshipradar.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "radar.dispatch")
public class DispatchProperties {

    /** rabbit = RabbitMQ 异步分发；direct = 单进程直接分发（无中间件环境） */
    private String mode = "direct";

    /** 单轮 outbox 扫描条数 */
    private int outboxBatchSize = 50;

    /** 单条投递最大失败次数，超过后进入 DEAD */
    private int maxDeliveryRetries = 5;
}
