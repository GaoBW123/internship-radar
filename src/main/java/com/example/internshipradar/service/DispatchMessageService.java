package com.example.internshipradar.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class DispatchMessageService {

    private final MatchingService matchingService;
    private final DeliveryService deliveryService;

    public void handle(String eventType, String payload) {
        switch (eventType) {
            case "JOB_CHANGED" -> matchingService.handleJobChanged(payload);
            case "NOTIFY_DISPATCH" -> deliveryService.handleDispatch(payload);
            default -> log.warn("忽略未知 outbox 事件类型: {}", eventType);
        }
    }
}
