package com.example.internshipradar.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.entity.DeliveryRecord;
import com.example.internshipradar.entity.SubscriptionRule;
import com.example.internshipradar.mapper.DeliveryRecordMapper;
import com.example.internshipradar.mapper.SubscriptionRuleMapper;
import com.example.internshipradar.model.AdminDeliveryView;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DeliveryAdminService {

    private final DeliveryRecordMapper deliveryRecordMapper;
    private final SubscriptionRuleMapper subscriptionRuleMapper;
    private final DeliveryRetryService deliveryRetryService;

    public List<AdminDeliveryView> list() {
        List<DeliveryRecord> deliveries = deliveryRecordMapper.selectList(
                Wrappers.<DeliveryRecord>lambdaQuery()
                        .orderByDesc(DeliveryRecord::getCreatedAt)
                        .orderByDesc(DeliveryRecord::getId)
                        .last("LIMIT 500"));
        if (deliveries.isEmpty()) {
            return List.of();
        }
        List<Integer> ruleIds = deliveries.stream()
                .map(DeliveryRecord::getRuleId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Integer, SubscriptionRule> rulesById = ruleIds.isEmpty()
                ? Map.of()
                : subscriptionRuleMapper.selectBatchIds(ruleIds).stream()
                        .collect(Collectors.toMap(SubscriptionRule::getId, Function.identity(), (a, b) -> a));
        return deliveries.stream().map(delivery -> toView(delivery, rulesById.get(delivery.getRuleId()))).toList();
    }

    public void retry(Long id) {
        deliveryRetryService.retryNow(id);
    }

    private AdminDeliveryView toView(DeliveryRecord delivery, SubscriptionRule rule) {
        return new AdminDeliveryView(
                delivery.getId(),
                delivery.getIdempotencyKey(),
                delivery.getUserId(),
                delivery.getRuleId(),
                rule == null ? "规则 #" + delivery.getRuleId() : rule.getRuleName(),
                delivery.getJobIds() == null ? List.of() : delivery.getJobIds(),
                delivery.getChannel(),
                delivery.getNotifyTarget(),
                delivery.getPayloadSummary(),
                delivery.getStatus(),
                delivery.getRetryCount(),
                delivery.getNextRetryAt(),
                delivery.getSentAt(),
                delivery.getErrorMsg(),
                delivery.getCreatedAt(),
                delivery.getUpdatedAt()
        );
    }
}
