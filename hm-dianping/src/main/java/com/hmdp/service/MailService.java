package com.hmdp.service;

import cn.hutool.core.util.StrUtil;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

/**
 * 邮件发送。默认走 QQ 邮箱 SMTP（smtp.qq.com:465 + SSL）；
 * 未配置授权码 MAIL_PASSWORD 时降级为仅打印日志，前端回显验证码方便本地演示。
 */
@Slf4j
@Service
public class MailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${spring.mail.host:}")
    private String host;

    @Value("${spring.mail.password:}")
    private String password;

    @Value("${hmdp.mail.from:}")
    private String from;

    public MailService(ObjectProvider<JavaMailSender> mailSenderProvider) {
        this.mailSenderProvider = mailSenderProvider;
    }

    /**
     * 是否已配置真实发信
     */
    public boolean isEnabled() {
        return StrUtil.isNotBlank(host) && StrUtil.isNotBlank(from) && StrUtil.isNotBlank(password);
    }

    /**
     * 发送验证码邮件
     *
     * @return true 表示已交给 SMTP 发出；false 表示未配置邮件服务，仅记录日志
     */
    public boolean sendCode(String email, String code, int expireMinutes) {
        if (!isEnabled()) {
            // 本地未配置 SMTP 时保留日志输出，方便演示；生产环境必须配置 MAIL_PASSWORD
            log.warn("[邮箱验证码] 未配置 QQ 邮箱授权码 MAIL_PASSWORD，验证码仅输出到日志：{} -> {}", email, code);
            return false;
        }
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            log.warn("[邮箱验证码] 邮件发送器不可用：{}", email);
            return false;
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(from, "麦麦点评");
            helper.setTo(email);
            helper.setSubject("【麦麦点评】邮箱验证码");
            helper.setText(buildHtml(code, expireMinutes), true);
            sender.send(message);
            log.debug("[邮箱验证码] 已发送：{}", email);
            return true;
        } catch (Exception e) {
            // 生产环境 SMTP 故障时验证码只能留在内存，绝不写日志/响应，避免被截获后冒用任意邮箱
            log.error("[邮箱验证码] 发送失败：{}", email, e);
            return false;
        }
    }

    private String buildHtml(String code, int expireMinutes) {
        return "<div style=\"font-family:-apple-system,'PingFang SC','Microsoft YaHei',sans-serif;"
                + "max-width:480px;margin:0 auto;padding:28px;border:1px solid #eee;border-radius:12px\">"
                + "<h2 style=\"margin:0 0 8px;color:#ff6633;font-size:20px\">麦麦点评</h2>"
                + "<p style=\"color:#666;font-size:14px\">你正在进行邮箱验证，验证码如下：</p>"
                + "<div style=\"font-size:34px;font-weight:700;letter-spacing:8px;color:#222;"
                + "background:#fff7f3;border-radius:10px;text-align:center;padding:16px 0;margin:18px 0\">"
                + code + "</div>"
                + "<p style=\"color:#999;font-size:12px\">验证码 " + expireMinutes
                + " 分钟内有效，请勿泄露给他人。若非本人操作，请忽略此邮件。</p>"
                + "</div>";
    }
}
