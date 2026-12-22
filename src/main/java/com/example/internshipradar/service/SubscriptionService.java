package com.example.internshipradar.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.internshipradar.config.SubscriptionProperties;
import com.example.internshipradar.entity.Subscriber;
import com.example.internshipradar.entity.SubscriptionRule;
import com.example.internshipradar.mapper.SubscriberMapper;
import com.example.internshipradar.mapper.SubscriptionRuleMapper;
import com.example.internshipradar.model.AdminSubscriberView;
import com.example.internshipradar.model.ApiException;
import com.example.internshipradar.model.SubscriptionRequest;
import com.example.internshipradar.model.SubscriptionView;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SubscriptionService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_UNSUBSCRIBED = "UNSUBSCRIBED";
    private static final List<String> DEFAULT_COMPANIES = List.of(
            "BAIDU", "NETEASE", "ALIBABA", "KUAISHOU", "XIAOHONGSHU", "MEITUAN", "BILIBILI");

    private final SubscriberMapper subscriberMapper;
    private final SubscriptionRuleMapper subscriptionRuleMapper;
    private final SubscriptionProperties subscriptionProperties;
    private final DirectMailService directMailService;

    @Transactional
    public SubscriptionView requestSubscription(SubscriptionRequest request) {
        String email = RuleValues.normalizeEmail(request.email());
        LocalDateTime now = LocalDateTime.now();

        Subscriber subscriber = subscriberMapper.selectOne(
                Wrappers.<Subscriber>lambdaQuery().eq(Subscriber::getEmail, email).last("LIMIT 1"));
        boolean creatingSubscriber = subscriber == null;
        if (creatingSubscriber) {
            subscriber = new Subscriber();
            subscriber.setEmail(email);
            subscriber.setToken(generateToken());
            subscriber.setCreatedAt(now);
        } else if (!StringUtils.hasText(subscriber.getToken())) {
            subscriber.setToken(generateToken());
        }
        subscriber.setStatus(STATUS_PENDING);
        subscriber.setTokenExpiresAt(now.plusMinutes(confirmTokenTtlMinutes()));
        subscriber.setConfirmedAt(null);
        subscriber.setUnsubscribedAt(null);
        subscriber.setUpdatedAt(now);
        if (creatingSubscriber) {
            subscriberMapper.insert(subscriber);
        } else {
            subscriberMapper.updateById(subscriber);
        }

        SubscriptionRule rule = findPrimaryRule(subscriber.getId());
        boolean creatingRule = rule == null;
        if (creatingRule) {
            rule = new SubscriptionRule();
            rule.setUserId(subscriber.getId());
            rule.setRuleName("岗位订阅");
            rule.setNotifyChannel("EMAIL");
            rule.setNotifyTarget(email);
            rule.setCompanies(request.companies() == null
                    ? DEFAULT_COMPANIES
                    : RuleValues.normalizeCompanies(request.companies()));
            rule.setJobTypes(RuleValues.normalizeJobTypes(request.jobTypes(), true));
            rule.setCities(request.cities() == null ? List.of() : RuleValues.normalizeCities(request.cities()));
            rule.setIncludeTags(request.tags() == null ? List.of() : RuleValues.normalizeTags(request.tags()));
            rule.setExcludeWords(request.excludeWords() == null
                    ? List.of()
                    : RuleValues.normalizeExcludeWords(request.excludeWords()));
            rule.setAggWindowSec(RuleValues.normalizeAggWindow(request.aggWindowSec(), 0));
            rule.setVersion(1);
            rule.setEnabled(false);
            rule.setCreatedAt(now);
            rule.setUpdatedAt(now);
            subscriptionRuleMapper.insert(rule);
        } else {
            if (request.companies() != null) {
                rule.setCompanies(RuleValues.normalizeCompanies(request.companies()));
            }
            if (request.jobTypes() != null) {
                rule.setJobTypes(RuleValues.normalizeJobTypes(request.jobTypes(), true));
            }
            if (request.cities() != null) {
                rule.setCities(RuleValues.normalizeCities(request.cities()));
            }
            if (request.tags() != null) {
                rule.setIncludeTags(RuleValues.normalizeTags(request.tags()));
            }
            if (request.excludeWords() != null) {
                rule.setExcludeWords(RuleValues.normalizeExcludeWords(request.excludeWords()));
            }
            if (request.aggWindowSec() != null) {
                rule.setAggWindowSec(RuleValues.normalizeAggWindow(request.aggWindowSec(), 0));
            }
            rule.setRuleName(StringUtils.hasText(rule.getRuleName()) ? rule.getRuleName() : "岗位订阅");
            rule.setNotifyChannel("EMAIL");
            rule.setNotifyTarget(email);
            rule.setEnabled(false);
            rule.setVersion(nextVersion(rule));
            rule.setUpdatedAt(now);
            subscriptionRuleMapper.updateById(rule);
        }

        directMailService.sendSubscriptionConfirmation(email, subscriber.getToken());
        return toView(subscriber, rule);
    }

    @Transactional
    public SubscriptionView confirmSubscription(String token) {
        Subscriber subscriber = requireByToken(token, "确认链接无效或已失效");
        LocalDateTime now = LocalDateTime.now();

        if (STATUS_UNSUBSCRIBED.equals(subscriber.getStatus())) {
            throw ApiException.badRequest("订阅已取消，请重新提交订阅");
        }
        if (STATUS_PENDING.equals(subscriber.getStatus())) {
            if (subscriber.getTokenExpiresAt() == null || now.isAfter(subscriber.getTokenExpiresAt())) {
                throw ApiException.badRequest("确认链接已过期，请重新提交订阅");
            }
            subscriber.setStatus(STATUS_ACTIVE);
            subscriber.setConfirmedAt(now);
            subscriber.setTokenExpiresAt(null);
            subscriber.setUnsubscribedAt(null);
            subscriber.setUpdatedAt(now);
            subscriberMapper.updateById(subscriber);

            SubscriptionRule rule = requirePrimaryRule(subscriber.getId());
            rule.setEnabled(true);
            rule.setVersion(nextVersion(rule));
            rule.setUpdatedAt(now);
            subscriptionRuleMapper.updateById(rule);
        }

        return toView(subscriber, requirePrimaryRule(subscriber.getId()));
    }

    public SubscriptionView getSubscription(String token) {
        Subscriber subscriber = requireByToken(token, "订阅链接无效或已失效");
        return toView(subscriber, requirePrimaryRule(subscriber.getId()));
    }

    @Transactional
    public SubscriptionView updateSubscription(String token, SubscriptionRequest request) {
        Subscriber subscriber = requireByToken(token, "订阅链接无效或已失效");
        if (STATUS_UNSUBSCRIBED.equals(subscriber.getStatus())) {
            throw ApiException.badRequest("订阅已取消，请重新提交订阅");
        }
        SubscriptionRule rule = requirePrimaryRule(subscriber.getId());
        LocalDateTime now = LocalDateTime.now();

        // 管理端点允许部分更新：未提供的字段保持原值，空数组表示清空不限。
        if (request.companies() != null) {
            rule.setCompanies(RuleValues.normalizeCompanies(request.companies()));
        }
        if (request.jobTypes() != null) {
            rule.setJobTypes(RuleValues.normalizeJobTypes(request.jobTypes(), true));
        }
        if (request.cities() != null) {
            rule.setCities(RuleValues.normalizeCities(request.cities()));
        }
        if (request.tags() != null) {
            rule.setIncludeTags(RuleValues.normalizeTags(request.tags()));
        }
        if (request.excludeWords() != null) {
            rule.setExcludeWords(RuleValues.normalizeExcludeWords(request.excludeWords()));
        }
        if (request.aggWindowSec() != null) {
            rule.setAggWindowSec(RuleValues.normalizeAggWindow(request.aggWindowSec(), 0));
        }
        rule.setEnabled(STATUS_ACTIVE.equals(subscriber.getStatus()));
        rule.setVersion(nextVersion(rule));
        rule.setUpdatedAt(now);
        subscriptionRuleMapper.updateById(rule);
        return toView(subscriber, rule);
    }

    @Transactional
    public void unsubscribe(String token) {
        Subscriber subscriber = requireByToken(token, "订阅链接无效或已失效");
        LocalDateTime now = LocalDateTime.now();
        if (!STATUS_UNSUBSCRIBED.equals(subscriber.getStatus())) {
            subscriber.setStatus(STATUS_UNSUBSCRIBED);
            subscriber.setUnsubscribedAt(now);
            subscriber.setTokenExpiresAt(null);
            subscriber.setUpdatedAt(now);
            subscriberMapper.updateById(subscriber);
        }
        SubscriptionRule rule = findPrimaryRule(subscriber.getId());
        if (rule != null && Boolean.TRUE.equals(rule.getEnabled())) {
            rule.setEnabled(false);
            rule.setVersion(nextVersion(rule));
            rule.setUpdatedAt(now);
            subscriptionRuleMapper.updateById(rule);
        }
    }

    public List<AdminSubscriberView> listSubscribers() {
        List<Subscriber> subscribers = subscriberMapper.selectList(
                Wrappers.<Subscriber>lambdaQuery()
                        .orderByDesc(Subscriber::getCreatedAt)
                        .orderByDesc(Subscriber::getId));
        if (subscribers.isEmpty()) {
            return List.of();
        }
        List<Long> userIds = subscribers.stream().map(Subscriber::getId).toList();
        List<SubscriptionRule> rules = subscriptionRuleMapper.selectList(
                Wrappers.<SubscriptionRule>lambdaQuery()
                        .in(SubscriptionRule::getUserId, userIds)
                        .orderByAsc(SubscriptionRule::getId));
        Map<Long, SubscriptionRule> primaryRuleByUserId = rules.stream()
                .collect(Collectors.toMap(SubscriptionRule::getUserId, Function.identity(), (first, second) -> first));
        return subscribers.stream()
                .map(subscriber -> toAdminView(subscriber, primaryRuleByUserId.get(subscriber.getId())))
                .toList();
    }

    private Subscriber requireByToken(String token, String errorMessage) {
        if (!StringUtils.hasText(token)) {
            throw ApiException.badRequest(errorMessage);
        }
        Subscriber subscriber = subscriberMapper.selectOne(
                Wrappers.<Subscriber>lambdaQuery()
                        .eq(Subscriber::getToken, token.trim())
                        .last("LIMIT 1"));
        if (subscriber == null) {
            throw ApiException.badRequest(errorMessage);
        }
        return subscriber;
    }

    private SubscriptionRule findPrimaryRule(Long userId) {
        return subscriptionRuleMapper.selectOne(
                Wrappers.<SubscriptionRule>lambdaQuery()
                        .eq(SubscriptionRule::getUserId, userId)
                        .orderByAsc(SubscriptionRule::getId)
                        .last("LIMIT 1"));
    }

    private SubscriptionRule requirePrimaryRule(Long userId) {
        SubscriptionRule rule = findPrimaryRule(userId);
        if (rule == null) {
            throw ApiException.badRequest("订阅规则不存在，请联系管理员");
        }
        return rule;
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private long confirmTokenTtlMinutes() {
        long ttl = subscriptionProperties.getConfirmTokenTtlMinutes();
        return ttl > 0 ? ttl : 2880;
    }

    private int nextVersion(SubscriptionRule rule) {
        return (rule.getVersion() == null ? 0 : rule.getVersion()) + 1;
    }

    private SubscriptionView toView(Subscriber subscriber, SubscriptionRule rule) {
        return new SubscriptionView(
                subscriber.getId(),
                rule.getId(),
                subscriber.getEmail(),
                subscriber.getStatus(),
                STATUS_ACTIVE.equals(subscriber.getStatus()),
                list(rule.getCompanies()),
                list(rule.getJobTypes()),
                list(rule.getCities()),
                list(rule.getIncludeTags()),
                list(rule.getExcludeWords()),
                rule.getAggWindowSec(),
                subscriber.getCreatedAt(),
                subscriber.getUpdatedAt(),
                subscriber.getUnsubscribedAt()
        );
    }

    private AdminSubscriberView toAdminView(Subscriber subscriber, SubscriptionRule rule) {
        return new AdminSubscriberView(
                subscriber.getId(),
                subscriber.getEmail(),
                subscriber.getStatus(),
                STATUS_ACTIVE.equals(subscriber.getStatus()),
                rule == null ? null : rule.getId(),
                rule == null ? List.of() : list(rule.getCompanies()),
                rule == null ? List.of() : list(rule.getJobTypes()),
                rule == null ? List.of() : list(rule.getCities()),
                rule == null ? List.of() : list(rule.getIncludeTags()),
                rule == null ? List.of() : list(rule.getExcludeWords()),
                rule == null ? 0 : rule.getAggWindowSec(),
                rule != null && Boolean.TRUE.equals(rule.getEnabled()),
                subscriber.getCreatedAt(),
                subscriber.getConfirmedAt(),
                subscriber.getUnsubscribedAt(),
                subscriber.getUpdatedAt()
        );
    }

    private List<String> list(List<String> values) {
        return values == null ? List.of() : values;
    }
}
