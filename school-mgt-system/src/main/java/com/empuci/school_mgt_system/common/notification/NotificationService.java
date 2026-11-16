package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import jakarta.annotation.PostConstruct;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.nio.charset.StandardCharsets;

/**
 * Fire-and-forget transactional e-mail (receipts, password resets, onboarding...).
 *
 * Announcement broadcasting is NOT here any more. It lives in
 * {@link AnnouncementBroadcastService} (API) and {@link AnnouncementWorker}
 * (delivery) so that every send is tracked, retried and recorded.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;

    @Value("${notification.active.provider:TWILIO}")
    private String activeProvider;

    @Value("${app.email.address}")
    private String emailAddress;

    @Value("${app.email.reply-to-address}")
    private String replyToAddress;

    @PostConstruct
    public void verifyActiveGatewayOnBoot() {
        log.info("========== NOTIFICATION GATEWAY CHECK ==========");
        log.info("The actual active provider string loaded by the JVM is: [{}]", activeProvider);
        log.info("================================================");
    }

    @Async // Dispatches the email on a separate background thread
    public void sendEmailNotification(NotificationModel model, String ccEmail) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    message,
                    MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                    StandardCharsets.UTF_8.name()
            );

            Context context = new Context();
            context.setVariables(model.templateVariables());

            String htmlContent = templateEngine.process(
                    "email/" + model.context().getTemplateName(),
                    context
            );

            String finalSubject = (model.customSubject() != null)
                    ? model.customSubject()
                    : model.context().getDefaultSubject();

            helper.setTo(model.recipientEmail());
            helper.setSubject(finalSubject);
            helper.setText(htmlContent, true);
            helper.setReplyTo(replyToAddress);
            helper.setFrom(emailAddress);

            if (ccEmail != null && !ccEmail.isBlank()) {
                helper.setCc(ccEmail);
            }

            mailSender.send(message);
            log.info("-> NOTIFICATION SUCCESS: Asynchronously dispatched [{}] email to {}", model.context(), model.recipientEmail());
            if (ccEmail != null && !ccEmail.isBlank()) {
                log.info("-> NOTIFICATION CC: Additional CC recipient added: {}", ccEmail);
            }

        } catch (Exception e) {
            log.error("-> NOTIFICATION FAILURE: Could not execute asynchronous email delivery. Error: {}", e.getMessage(), e);
        }
    }
}
