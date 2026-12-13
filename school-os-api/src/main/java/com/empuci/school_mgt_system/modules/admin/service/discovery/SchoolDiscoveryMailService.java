package com.empuci.school_mgt_system.modules.admin.service.discovery;

import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Asynchronous delivery of the discovery code. Deliberately does not use the
 * generic NotificationService: that service logs the recipient address, which
 * is forbidden for discovery mail. This implementation logs only the event.
 */
@Service
@Slf4j
public class SchoolDiscoveryMailService {

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;

    @Value("${app.email.address}")
    private String fromAddress;

    @Value("${app.email.reply-to-address}")
    private String replyToAddress;

    public SchoolDiscoveryMailService(JavaMailSender mailSender, TemplateEngine templateEngine) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
    }

    /** Called from an after-commit callback; never logs the address or the code. */
    @Async
    public void sendCode(String recipient, String code, int expiryMinutes) {
        try {
            Context context = new Context();
            context.setVariables(Map.of(
                    "productName", "School OS",
                    "code", code,
                    "expiryMinutes", expiryMinutes));
            String html = templateEngine.process("email/" + EmailContext.SCHOOL_DISCOVERY_CODE.getTemplateName(), context);

            var message = mailSender.createMimeMessage();
            var helper = new MimeMessageHelper(message,
                    MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, StandardCharsets.UTF_8.name());
            helper.setTo(recipient);
            helper.setSubject(EmailContext.SCHOOL_DISCOVERY_CODE.getDefaultSubject());
            helper.setText(html, true);
            helper.setFrom(fromAddress);
            helper.setReplyTo(replyToAddress);
            mailSender.send(message);
            log.info("School discovery verification code email dispatched");
        } catch (Exception ex) {
            // Never include the address, code or template variables in the log.
            log.warn("School discovery verification code email could not be dispatched: {}",
                    ex.getClass().getSimpleName());
        }
    }
}
