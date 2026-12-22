package com.example.internshipradar.service;

import com.example.internshipradar.model.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class RuleValues {

    static final Set<String> JOB_TYPES = Set.of("INTERN", "CAMPUS");
    static final Set<String> CHANNELS = Set.of("FEISHU", "EMAIL", "WEBHOOK");

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private RuleValues() {
    }

    static String normalizeEmail(String value) {
        if (!StringUtils.hasText(value)) {
            throw ApiException.badRequest("请输入邮箱地址");
        }
        String email = value.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 255 || !EMAIL_PATTERN.matcher(email).matches()) {
            throw ApiException.badRequest("邮箱地址格式不正确");
        }
        return email;
    }

    static List<String> normalizeJobTypes(List<String> values, boolean defaultBoth) {
        List<String> cleaned = cleanList(values, false, "岗位类型", 2, 16);
        if (cleaned.isEmpty()) {
            if (defaultBoth) {
                return List.of("INTERN", "CAMPUS");
            }
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String value : cleaned) {
            String normalized = value.toUpperCase(Locale.ROOT);
            if (!JOB_TYPES.contains(normalized)) {
                throw ApiException.badRequest("岗位类型只能是 INTERN 或 CAMPUS");
            }
            result.add(normalized);
        }
        return List.copyOf(new LinkedHashSet<>(result));
    }

    static List<String> normalizeCompanies(List<String> values) {
        return cleanList(values, true, "公司", 30, 32).stream()
                .map(value -> value.toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
    }

    static List<String> normalizeCities(List<String> values) {
        return cleanList(values, false, "城市", 30, 32);
    }

    static List<String> normalizeTags(List<String> values) {
        return cleanList(values, true, "技术方向", 30, 32);
    }

    static List<String> normalizeExcludeWords(List<String> values) {
        return cleanList(values, false, "排除词", 30, 32);
    }

    static List<String> cleanList(List<String> values, boolean lowerCase, String label, int maxItems,
                                  int maxLength) {
        if (values == null) {
            return List.of();
        }
        LinkedHashSet<String> cleaned = new LinkedHashSet<>();
        for (String value : values) {
            if (!StringUtils.hasText(value)) {
                continue;
            }
            String item = lowerCase ? value.trim().toLowerCase(Locale.ROOT) : value.trim();
            if (item.length() > maxLength) {
                throw ApiException.badRequest(label + "中存在过长的内容（最多 " + maxLength + " 个字符）");
            }
            cleaned.add(item);
            if (cleaned.size() > maxItems) {
                throw ApiException.badRequest(label + "最多填写 " + maxItems + " 项");
            }
        }
        return List.copyOf(cleaned);
    }

    static String normalizeRuleName(String value) {
        if (!StringUtils.hasText(value)) {
            throw ApiException.badRequest("规则名称不能为空");
        }
        String name = value.trim();
        if (name.length() > 64) {
            throw ApiException.badRequest("规则名称最多 64 个字符");
        }
        return name;
    }

    static String normalizeChannel(String value) {
        if (!StringUtils.hasText(value)) {
            throw ApiException.badRequest("触达渠道不能为空");
        }
        String channel = value.trim().toUpperCase(Locale.ROOT);
        if (!CHANNELS.contains(channel)) {
            throw ApiException.badRequest("触达渠道只能是 FEISHU、EMAIL 或 WEBHOOK");
        }
        return channel;
    }

    static String normalizeTarget(String channel, String value) {
        if (!StringUtils.hasText(value)) {
            throw ApiException.badRequest("通知目标不能为空");
        }
        String target = value.trim();
        if (target.length() > 512) {
            throw ApiException.badRequest("通知目标最多 512 个字符");
        }
        if ("EMAIL".equals(channel)) {
            normalizeEmail(target);
        } else if (!target.regionMatches(true, 0, "http://", 0, 7)
                && !target.regionMatches(true, 0, "https://", 0, 8)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WEBHOOK / 飞书通知目标必须是 http(s) 地址");
        }
        return target;
    }

    static int normalizeAggWindow(Integer value, int fallback) {
        int seconds = value == null ? fallback : value;
        if (seconds < 0 || seconds > 86400) {
            throw ApiException.badRequest("聚合窗口必须在 0 到 86400 秒之间");
        }
        return seconds;
    }
}
