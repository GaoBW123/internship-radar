package com.example.internshipradar.service;

import com.example.internshipradar.entity.OutboxMessage;
import com.example.internshipradar.mapper.OutboxMessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OutboxWriter {

    private final OutboxMessageMapper outboxMessageMapper;
    private final ObjectMapper objectMapper;

    public void append(String eventType, String exchangeName, String routingKey, Object payload) {
        OutboxMessage message = new OutboxMessage();
        message.setEventId(UUID.randomUUID().toString().replace("-", ""));
        message.setEventType(eventType);
        message.setExchangeName(exchangeName);
        message.setRoutingKey(routingKey);
        message.setStatus("NEW");
        message.setRetryCount(0);
        message.setNextRetryAt(LocalDateTime.now());
        try {
            message.setPayload(objectMapper.writeValueAsString(payload));
        } catch (Exception exception) {
            throw new IllegalStateException("序列化 outbox 消息失败", exception);
        }
        outboxMessageMapper.insert(message);
    }
}
