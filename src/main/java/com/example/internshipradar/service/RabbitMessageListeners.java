package com.example.internshipradar.service;

import com.example.internshipradar.config.MessagingNames;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "radar.dispatch", name = "mode", havingValue = "rabbit")
public class RabbitMessageListeners {

    private final DispatchMessageService dispatchMessageService;

    @RabbitListener(queues = MessagingNames.JOB_QUEUE)
    public void onJobChanged(String payload) {
        dispatchMessageService.handle("JOB_CHANGED", payload);
    }

    @RabbitListener(queues = MessagingNames.NOTIFY_QUEUE)
    public void onNotifyDispatch(String payload) {
        dispatchMessageService.handle("NOTIFY_DISPATCH", payload);
    }
}
