package com.example.internshipradar.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.entity.SubscriptionRule;
import com.example.internshipradar.mapper.SubscriptionRuleMapper;
import com.example.internshipradar.model.ApiException;
import com.example.internshipradar.model.RuleRequest;
import com.example.internshipradar.model.RuleView;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SubscriptionRuleService {

    private final SubscriptionRuleMapper subscriptionRuleMapper;

    public List<RuleView> list() {
        return subscriptionRuleMapper.selectList(
                        Wrappers.<SubscriptionRule>lambdaQuery().orderByAsc(SubscriptionRule::getId))
                .stream()
                .map(this::toView)
                .toList();
    }

    public RuleView get(Integer id) {
        return toView(requireRule(id));
    }

    @Transactional
    public RuleView create(RuleRequest request) {
        LocalDateTime now = LocalDateTime.now();
        SubscriptionRule rule = new SubscriptionRule();
        rule.setUserId(request.userId() == null ? 1L : requireUserId(request.userId()));
        rule.setRuleName(RuleValues.normalizeRuleName(request.ruleName()));
        rule.setCompanies(request.companies() == null
                ? List.of()
                : RuleValues.normalizeCompanies(request.companies()));
        rule.setJobTypes(RuleValues.normalizeJobTypes(request.jobTypes(), true));
        rule.setCities(request.cities() == null ? List.of() : RuleValues.normalizeCities(request.cities()));
        rule.setIncludeTags(request.includeTags() == null
                ? List.of()
                : RuleValues.normalizeTags(request.includeTags()));
        rule.setExcludeWords(request.excludeWords() == null
                ? List.of()
                : RuleValues.normalizeExcludeWords(request.excludeWords()));
        rule.setNotifyChannel(RuleValues.normalizeChannel(request.notifyChannel()));
        rule.setNotifyTarget(RuleValues.normalizeTarget(rule.getNotifyChannel(), request.notifyTarget()));
        rule.setAggWindowSec(RuleValues.normalizeAggWindow(request.aggWindowSec(), 0));
        rule.setEnabled(request.enabled() == null || request.enabled());
        rule.setVersion(1);
        rule.setCreatedAt(now);
        rule.setUpdatedAt(now);
        subscriptionRuleMapper.insert(rule);
        return toView(rule);
    }

    @Transactional
    public RuleView update(Integer id, RuleRequest request) {
        SubscriptionRule rule = requireRule(id);
        LocalDateTime now = LocalDateTime.now();

        if (request.userId() != null) {
            rule.setUserId(requireUserId(request.userId()));
        }
        if (request.ruleName() != null) {
            rule.setRuleName(RuleValues.normalizeRuleName(request.ruleName()));
        }
        if (request.companies() != null) {
            rule.setCompanies(RuleValues.normalizeCompanies(request.companies()));
        }
        if (request.jobTypes() != null) {
            rule.setJobTypes(RuleValues.normalizeJobTypes(request.jobTypes(), true));
        }
        if (request.cities() != null) {
            rule.setCities(RuleValues.normalizeCities(request.cities()));
        }
        if (request.includeTags() != null) {
            rule.setIncludeTags(RuleValues.normalizeTags(request.includeTags()));
        }
        if (request.excludeWords() != null) {
            rule.setExcludeWords(RuleValues.normalizeExcludeWords(request.excludeWords()));
        }
        if (request.notifyChannel() != null || request.notifyTarget() != null) {
            String channel = request.notifyChannel() != null
                    ? RuleValues.normalizeChannel(request.notifyChannel())
                    : rule.getNotifyChannel();
            String target = request.notifyTarget() != null ? request.notifyTarget() : rule.getNotifyTarget();
            rule.setNotifyChannel(channel);
            rule.setNotifyTarget(RuleValues.normalizeTarget(channel, target));
        }
        if (request.aggWindowSec() != null) {
            rule.setAggWindowSec(RuleValues.normalizeAggWindow(request.aggWindowSec(), 0));
        }
        if (request.enabled() != null) {
            rule.setEnabled(request.enabled());
        }
        rule.setVersion((rule.getVersion() == null ? 0 : rule.getVersion()) + 1);
        rule.setUpdatedAt(now);
        subscriptionRuleMapper.updateById(rule);
        return toView(rule);
    }

    @Transactional
    public void delete(Integer id) {
        SubscriptionRule rule = requireRule(id);
        subscriptionRuleMapper.deleteById(rule.getId());
    }

    private Long requireUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw ApiException.badRequest("用户 ID 必须为正整数");
        }
        return userId;
    }

    private SubscriptionRule requireRule(Integer id) {
        SubscriptionRule rule = id == null ? null : subscriptionRuleMapper.selectById(id);
        if (rule == null) {
            throw ApiException.notFound("订阅规则不存在");
        }
        return rule;
    }

    private RuleView toView(SubscriptionRule rule) {
        return new RuleView(
                rule.getId(),
                rule.getUserId(),
                rule.getRuleName(),
                list(rule.getCompanies()),
                list(rule.getJobTypes()),
                list(rule.getCities()),
                list(rule.getIncludeTags()),
                list(rule.getExcludeWords()),
                rule.getNotifyChannel(),
                rule.getNotifyTarget(),
                rule.getAggWindowSec(),
                Boolean.TRUE.equals(rule.getEnabled()),
                rule.getVersion(),
                rule.getCreatedAt(),
                rule.getUpdatedAt()
        );
    }

    private List<String> list(List<String> values) {
        return values == null ? List.of() : values;
    }
}
