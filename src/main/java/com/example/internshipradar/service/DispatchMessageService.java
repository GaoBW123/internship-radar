package com.example.internshipradar.service;

import com.example.internshipradar.config.WorkloadContext;
import com.example.internshipradar.config.WorkloadPool;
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
            case "JOB_CHANGED" -> WorkloadContext.run(WorkloadPool.MATCHING,
                    () -> matchingService.handleJobChanged(payload));
            case "NOTIFY_DISPATCH" -> WorkloadContext.run(WorkloadPool.DELIVERY,
                    () -> deliveryService.handleDispatch(payload));
            default -> log.warn("忽略未知 outbox 事件类型: {}", eventType);
        }
    }
}
