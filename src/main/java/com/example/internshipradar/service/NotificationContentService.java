package com.example.internshipradar.service;

import com.example.internshipradar.entity.DeliveryRecord;
import com.example.internshipradar.entity.JobPosting;
import com.example.internshipradar.entity.SubscriptionRule;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class NotificationContentService {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public String buildDigestHtml(String ruleName, List<JobPosting> jobs, String manageUrl, String siteUrl) {
        StringBuilder html = new StringBuilder();
        html.append("<div style=\"font-family: Arial, 'Microsoft YaHei', sans-serif; font-size: 14px; color: #333; line-height: 1.8;\">");
        html.append("<h2 style=\"margin: 0 0 8px; font-size: 18px; color: #111;\">实习雷达 · 岗位汇总</h2>");
        if (StringUtils.hasText(ruleName)) {
            html.append("<p style=\"margin: 0 0 4px; color: #666; font-size: 12px;\">规则：")
                    .append(HtmlUtils.htmlEscape(ruleName))
                    .append("</p>");
        }
        html.append("<p style=\"margin: 0 0 18px;\">本次共命中 ")
                .append(jobs.size())
                .append(" 个新岗位：</p>");
        if (StringUtils.hasText(siteUrl)) {
            html.append("<p style=\"margin: -8px 0 18px; color: #666; font-size: 12px;\">")
                    .append("查看更多岗位请访问主站：<a href=\"")
                    .append(HtmlUtils.htmlEscape(siteUrl))
                    .append("\" style=\"color: #0f766e;\">")
                    .append(HtmlUtils.htmlEscape(siteUrl))
                    .append("</a></p>");
        }
        html.append("<ol style=\"margin: 0 0 18px; padding-left: 22px;\">");
        for (JobPosting job : jobs) {
            html.append("<li style=\"margin-bottom: 14px;\">");
            html.append("<a href=\"").append(HtmlUtils.htmlEscape(job.getApplyUrl()))
                    .append("\" style=\"color: #0f766e; font-weight: 600;\">")
                    .append(HtmlUtils.htmlEscape(job.getTitle()))
                    .append("</a>");
            html.append("<div style=\"margin-top: 3px; color: #666; font-size: 12px;\">")
                    .append(HtmlUtils.htmlEscape(jobMeta(job)))
                    .append("</div>");
            if (job.getTechTags() != null && !job.getTechTags().isEmpty()) {
                html.append("<div style=\"margin-top: 3px; color: #999; font-size: 12px;\">")
                        .append(HtmlUtils.htmlEscape(String.join(" · ", job.getTechTags())))
                        .append("</div>");
            }
            html.append("</li>");
        }
        html.append("</ol>");
        html.append("<p style=\"margin: 0 0 4px; color: #888; font-size: 12px;\">汇总生成时间：")
                .append(TIME_FORMAT.format(LocalDateTime.now()))
                .append("</p>");
        if (StringUtils.hasText(manageUrl)) {
            html.append("<p style=\"margin: 6px 0 0; color: #888; font-size: 12px;\">")
                    .append("如需修改关注条件或退订，请<a href=\"")
                    .append(HtmlUtils.htmlEscape(manageUrl))
                    .append("\" style=\"color: #0f766e;\">点击这里</a>。</p>");
        }
        html.append("</div>");
        return html.toString();
    }

    public String buildFeishuText(String ruleName, List<JobPosting> jobs) {
        StringBuilder text = new StringBuilder();
        text.append("实习雷达 · ").append(StringUtils.hasText(ruleName) ? ruleName : "岗位汇总")
                .append("\n本次共命中 ").append(jobs.size()).append(" 个新岗位：\n");
        int index = 1;
        for (JobPosting job : jobs) {
            text.append("\n").append(index++).append(". ").append(job.getTitle())
                    .append("\n").append(jobMeta(job))
                    .append("\n").append(job.getApplyUrl());
        }
        return text.toString();
    }

    public Map<String, Object> buildWebhookPayload(DeliveryRecord delivery, SubscriptionRule rule,
                                                   List<JobPosting> jobs) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("event", "RADAR_DIGEST");
        payload.put("deliveryId", delivery.getId());
        payload.put("ruleId", delivery.getRuleId());
        payload.put("ruleName", rule == null ? "岗位汇总" : rule.getRuleName());
        payload.put("jobCount", jobs.size());
        payload.put("generatedAt", TIME_FORMAT.format(LocalDateTime.now()));
        List<Map<String, Object>> items = new ArrayList<>();
        for (JobPosting job : jobs) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", job.getId());
            item.put("title", job.getTitle());
            item.put("companyCode", job.getCompanyCode());
            item.put("companyName", companyLabel(job.getCompanyCode()));
            item.put("jobType", job.getJobType());
            item.put("jobTypeName", jobTypeLabel(job.getJobType()));
            item.put("category", job.getCategory());
            item.put("department", job.getDepartment());
            item.put("cities", job.getCities());
            item.put("cityDisplay", job.getCityDisplay());
            item.put("techTags", job.getTechTags());
            item.put("applyUrl", job.getApplyUrl());
            item.put("publishTime", job.getPublishTime() == null ? null : job.getPublishTime().toString());
            item.put("firstSeenAt", job.getFirstSeenAt() == null ? null : job.getFirstSeenAt().toString());
            items.add(item);
        }
        payload.put("jobs", items);
        return payload;
    }

    private String jobMeta(JobPosting job) {
        String city = StringUtils.hasText(job.getCityDisplay()) ? job.getCityDisplay() : "城市未知";
        return companyLabel(job.getCompanyCode()) + " · " + jobTypeLabel(job.getJobType()) + " · " + city;
    }

    private String companyLabel(String companyCode) {
        return switch (companyCode == null ? "" : companyCode.toUpperCase()) {
            case "BAIDU" -> "百度";
            case "NETEASE" -> "网易";
            case "ALIBABA" -> "阿里";
            case "KUAISHOU" -> "快手";
            case "XIAOHONGSHU" -> "小红书";
            case "MEITUAN" -> "美团";
            case "BILIBILI" -> "哔哩哔哩";
            default -> companyCode == null ? "未知公司" : companyCode;
        };
    }

    private String jobTypeLabel(String jobType) {
        return switch (jobType == null ? "" : jobType.toUpperCase()) {
            case "INTERN" -> "实习";
            case "CAMPUS" -> "校招";
            default -> jobType == null ? "岗位" : jobType;
        };
    }
}
