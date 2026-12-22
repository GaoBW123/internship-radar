package com.example.internshipradar.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.config.DispatchProperties;
import com.example.internshipradar.config.WorkloadContext;
import com.example.internshipradar.config.WorkloadPool;
import com.example.internshipradar.entity.OutboxMessage;
import com.example.internshipradar.mapper.OutboxMessageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxPublisher {

    private final OutboxMessageMapper outboxMessageMapper;
    private final DispatchMessageService dispatchMessageService;
    private final DispatchProperties dispatchProperties;
    private final RabbitTemplate rabbitTemplate;

    @Scheduled(initialDelay = 8000, fixedDelayString = "${radar.dispatch.outbox-poll-ms:2000}")
    public void publishPending() {
        WorkloadContext.run(WorkloadPool.DELIVERY, this::publishPendingInternal);
    }

    private void publishPendingInternal() {
        int batchSize = Math.max(1, dispatchProperties.getOutboxBatchSize());
        List<OutboxMessage> messages = outboxMessageMapper.selectList(
                Wrappers.<OutboxMessage>lambdaQuery()
                        .in(OutboxMessage::getStatus, List.of("NEW", "FAILED"))
                        .le(OutboxMessage::getNextRetryAt, LocalDateTime.now())
                        .orderByAsc(OutboxMessage::getId)
                        .last("LIMIT " + batchSize));
        for (OutboxMessage message : messages) {
            try {
                if (isRabbitMode()) {
                    CorrelationData correlation = new CorrelationData(message.getEventId());
                    rabbitTemplate.convertAndSend(message.getExchangeName(), message.getRoutingKey(),
                            message.getPayload(), correlation);
                    CorrelationData.Confirm confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
                    if (!confirm.isAck()) {
                        throw new IllegalStateException("RabbitMQ 拒绝消息发布: " + confirm.getReason());
                    }
                } else {
                    dispatchMessageService.handle(message.getEventType(), message.getPayload());
                }
                outboxMessageMapper.update(null,
                        Wrappers.<OutboxMessage>lambdaUpdate()
                                .eq(OutboxMessage::getId, message.getId())
                                .set(OutboxMessage::getStatus, "SENT"));
            } catch (Exception exception) {
                markFailed(message, exception);
            }
        }
    }

    private boolean isRabbitMode() {
        return "rabbit".equalsIgnoreCase(dispatchProperties.getMode());
    }

    private void markFailed(OutboxMessage message, Exception exception) {
        int retryCount = (message.getRetryCount() == null ? 0 : message.getRetryCount()) + 1;
        long delaySeconds = Math.min(300L, 5L * (1L << Math.min(retryCount, 6)));
        LocalDateTime nextRetryAt = LocalDateTime.now().plusSeconds(delaySeconds);
        outboxMessageMapper.update(null,
                Wrappers.<OutboxMessage>lambdaUpdate()
                        .eq(OutboxMessage::getId, message.getId())
                        .set(OutboxMessage::getStatus, "FAILED")
                        .set(OutboxMessage::getRetryCount, retryCount)
                        .set(OutboxMessage::getNextRetryAt, nextRetryAt));
        log.warn("outbox 发布失败: id={}, type={}, retry={}, error={}",
                message.getId(), message.getEventType(), retryCount, exception.getMessage());
    }
}
