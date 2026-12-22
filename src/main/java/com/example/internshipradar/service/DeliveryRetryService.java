package com.example.internshipradar.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.config.DispatchProperties;
import com.example.internshipradar.config.MessagingNames;
import com.example.internshipradar.config.WorkloadContext;
import com.example.internshipradar.config.WorkloadPool;
import com.example.internshipradar.entity.DeliveryRecord;
import com.example.internshipradar.mapper.DeliveryRecordMapper;
import com.example.internshipradar.model.ApiException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeliveryRetryService {

    private final DeliveryRecordMapper deliveryRecordMapper;
    private final OutboxWriter outboxWriter;
    private final DispatchProperties dispatchProperties;
    private final TransactionTemplate transactionTemplate;

    @Scheduled(initialDelay = 12000, fixedDelayString = "${radar.dispatch.retry-poll-ms:30000}")
    public void enqueueDueRetries() {
        WorkloadContext.run(WorkloadPool.DELIVERY,
                () -> transactionTemplate.executeWithoutResult(status -> enqueueDueRetriesInternal()));
    }

    private void enqueueDueRetriesInternal() {
        LocalDateTime now = LocalDateTime.now();
        int maxRetries = Math.max(1, dispatchProperties.getMaxDeliveryRetries());
        List<DeliveryRecord> due = deliveryRecordMapper.selectList(
                Wrappers.<DeliveryRecord>lambdaQuery()
                        .eq(DeliveryRecord::getStatus, "FAILED")
                        .le(DeliveryRecord::getNextRetryAt, now)
                        .lt(DeliveryRecord::getRetryCount, maxRetries)
                        .orderByAsc(DeliveryRecord::getNextRetryAt)
                        .last("LIMIT 50"));
        for (DeliveryRecord delivery : due) {
            delivery.setNextRetryAt(now.plusMinutes(5));
            delivery.setUpdatedAt(now);
            deliveryRecordMapper.updateById(delivery);
            outboxWriter.append("NOTIFY_DISPATCH", MessagingNames.NOTIFY_EXCHANGE,
                    MessagingNames.NOTIFY_ROUTING_KEY, Map.of("deliveryId", delivery.getId()));
            log.info("投递重试已入队: deliveryId={}, previousRetry={}", delivery.getId(), delivery.getRetryCount());
        }
    }

    public void retryNow(Long deliveryId) {
        WorkloadContext.run(WorkloadPool.DELIVERY,
                () -> transactionTemplate.executeWithoutResult(status -> retryNowInternal(deliveryId)));
    }

    private void retryNowInternal(Long deliveryId) {
        DeliveryRecord delivery = deliveryRecordMapper.selectById(deliveryId);
        if (delivery == null) {
            throw ApiException.notFound("投递记录不存在");
        }
        if ("SUCCESS".equals(delivery.getStatus())) {
            throw ApiException.badRequest("该投递已成功，无需重试");
        }
        LocalDateTime now = LocalDateTime.now();
        delivery.setStatus("FAILED");
        delivery.setRetryCount(0);
        delivery.setErrorMsg("");
        delivery.setNextRetryAt(now.plusMinutes(5));
        delivery.setUpdatedAt(now);
        deliveryRecordMapper.updateById(delivery);
        outboxWriter.append("NOTIFY_DISPATCH", MessagingNames.NOTIFY_EXCHANGE,
                MessagingNames.NOTIFY_ROUTING_KEY, Map.of("deliveryId", delivery.getId()));
    }
}
