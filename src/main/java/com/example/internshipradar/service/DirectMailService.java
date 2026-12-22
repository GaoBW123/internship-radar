package com.example.internshipradar.service;

import com.aliyun.dm20151123.Client;
import com.aliyun.dm20151123.models.SingleSendMailRequest;
import com.aliyun.dm20151123.models.SingleSendMailResponse;
import com.example.internshipradar.config.AliyunDmProperties;
import com.example.internshipradar.config.SubscriptionProperties;
import com.example.internshipradar.entity.JobPosting;
import com.example.internshipradar.model.ApiException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class DirectMailService {

    private static final DateTimeFormatter SUBJECT_DATE = DateTimeFormatter.ofPattern("MM-dd");

    private final Client directMailClient;
    private final AliyunDmProperties directMailProperties;
    private final SubscriptionProperties subscriptionProperties;
    private final NotificationContentService contentService;

    public void sendSubscriptionConfirmation(String toEmail, String token) {
        requireConfigured();
        String confirmUrl = buildFrontendUrl("subscribe/confirm", token);
        String siteUrl = publicBaseUrl();
        String subject = "请确认订阅：实习雷达岗位提醒";
        String html = """
                <div style="font-family: Arial, 'Microsoft YaHei', sans-serif; font-size: 14px; color: #333; line-height: 1.8;">
                  <p>你好，</p>
                  <p>你正在订阅「实习雷达」的百度 / 网易校招与实习岗位提醒。</p>
                  <p>请点击下面的链接确认订阅，链接在 %s 内有效：</p>
                  <p><a href="%s" style="color: #0f766e;">确认订阅</a></p>
                  <p style="color: #888; font-size: 12px;">如果按钮无法点击，请复制以下链接到浏览器打开：<br>%s</p>
                  <p>确认后，系统会在每天 09:00、13:00、18:00 汇总发送符合你关注条件的岗位。</p>
                  <p>也可以先访问实习雷达主站查看当前岗位：<a href="%s" style="color: #0f766e;">%s</a></p>
                  <p style="color: #888; font-size: 12px;">如果这不是你本人的操作，请忽略本邮件。</p>
                </div>
                """.formatted(validityText(), confirmUrl, confirmUrl,
                HtmlUtils.htmlEscape(siteUrl), HtmlUtils.htmlEscape(siteUrl));
        sendHtml(toEmail, subject, html, "订阅确认邮件");
    }

    public void sendDigest(String toEmail, String ruleName, List<JobPosting> jobs, String manageUrl) {
        requireConfigured();
        if (jobs == null || jobs.isEmpty()) {
            throw new IllegalArgumentException("汇总邮件没有可发送的岗位");
        }
        String subject = "实习雷达 · " + SUBJECT_DATE.format(LocalDate.now()) + " 岗位汇总（" + jobs.size() + "）";
        String html = contentService.buildDigestHtml(ruleName, jobs, manageUrl, publicBaseUrl());
        sendHtml(toEmail, subject, html, "岗位汇总邮件");
    }

    private void sendHtml(String toEmail, String subject, String html, String mailLabel) {
        SingleSendMailRequest request = new SingleSendMailRequest()
                .setAccountName(directMailProperties.getAccountName())
                .setAddressType(1)
                .setReplyToAddress(true)
                .setToAddress(toEmail)
                .setSubject(subject)
                .setHtmlBody(html);
        if (StringUtils.hasText(directMailProperties.getFromAlias())) {
            request.setFromAlias(directMailProperties.getFromAlias().trim());
        }

        try {
            SingleSendMailResponse response = directMailClient.singleSendMail(request);
            if (response.getStatusCode() != null
                    && (response.getStatusCode() < 200 || response.getStatusCode() >= 300)) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, mailLabel + "发送失败，请稍后重试");
            }
            String requestId = response.getBody() == null ? null : response.getBody().getRequestId();
            log.info("{}已提交，recipient={}, requestId={}", mailLabel, maskEmail(toEmail), requestId);
        } catch (ApiException exception) {
            throw exception;
        } catch (Exception exception) {
            log.error("DirectMail {}发送失败，recipient={}, error={}", mailLabel, maskEmail(toEmail),
                    exception.getMessage());
            throw ApiException.gatewayError(mailLabel + "发送失败，请稍后重试");
        }
    }

    private void requireConfigured() {
        if (!StringUtils.hasText(directMailProperties.getAccessKeyId())
                || !StringUtils.hasText(directMailProperties.getAccessKeySecret())
                || !StringUtils.hasText(directMailProperties.getAccountName())) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "邮件服务尚未配置");
        }
    }

    private String buildFrontendUrl(String route, String token) {
        return publicBaseUrl() + "/#/" + route + "?token=" + token;
    }

    private String publicBaseUrl() {
        String baseUrl = StringUtils.hasText(subscriptionProperties.getPublicBaseUrl())
                ? subscriptionProperties.getPublicBaseUrl().trim()
                : "http://127.0.0.1:5173";
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl;
    }

    private String validityText() {
        long minutes = subscriptionProperties.getConfirmTokenTtlMinutes();
        if (minutes <= 0) {
            minutes = 2880;
        }
        if (minutes >= 60 && minutes % 60 == 0) {
            return (minutes / 60) + " 小时";
        }
        return minutes + " 分钟";
    }

    private String maskEmail(String email) {
        if (!StringUtils.hasText(email)) {
            return "***";
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        return email.substring(0, 1) + "***" + email.substring(at);
    }
}
