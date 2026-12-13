package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.annotation.PostConstruct;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Transactional e-mail delivery (receipts, password resets, onboarding...).
 *
 * <p>Essential account/security messages are always delivered. School-initiated
 * external communications are gated by the organisation's {@code external_notifications}
 * entitlement on the calling request thread, before the work is handed to the
 * asynchronous sender. Announcement broadcasting is NOT here any more: it lives
 * in {@link AnnouncementBroadcastService} and {@link AnnouncementWorker}.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final Set<EmailContext> ESSENTIAL_CONTEXTS = EnumSet.of(
            EmailContext.PASSWORD_RESET,
            EmailContext.ACCOUNT_CREATION,
            EmailContext.SCHOOL_REGISTRATION_CONFIRMED,
            EmailContext.CAREER_CANDIDATE_EMAIL_VERIFICATION,
            EmailContext.CAREER_CANDIDATE_PASSWORD_RESET,
            EmailContext.CAREER_APPLICATION_SUBMITTED,
            EmailContext.CAREER_APPLICATION_STATUS_UPDATED,
            EmailContext.CAREER_INTERVIEW_INVITATION,
            EmailContext.CAREER_INTERVIEW_RESCHEDULED,
            EmailContext.CAREER_INTERVIEW_CANCELLED,
            EmailContext.CAREER_INTERVIEW_REMINDER,
            EmailContext.CAREER_INTERVIEW_ASSIGNED
            // CAREER_OFFER_* are school-initiated external notifications and respect external_notifications entitlement.
    );

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;
    private final PlanEntitlementService entitlementService;

    // Call through the proxy so @Async is applied; self-invocation would be synchronous.
    @Autowired
    @Lazy
    private NotificationService self;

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
        log.info("================================================================");
    }

    /** Entry point used by all callers. Essential security mail bypasses subscription gating. */
    public void sendEmailNotification(NotificationModel model, String ccEmail) {
        UUID organizationId = ESSENTIAL_CONTEXTS.contains(model.context())
                ? null : TenantContext.getOrganizationId();
        sendEmailNotification(model, ccEmail, organizationId);
    }

    public void sendEmailNotificationForOrganization(NotificationModel model, UUID organizationId) {
        sendEmailNotification(model, null, organizationId);
    }

    private void sendEmailNotification(NotificationModel model, String ccEmail, UUID organizationId) {
        if (organizationId != null) {
            entitlementService.assertFeatureAllowed(
                    organizationId,
                    PlanEntitlementService.EXTERNAL_NOTIFICATIONS,
                    "external notification delivery");
        }
        self.deliverAsync(model, ccEmail, organizationId);
    }

    /**
     * Worker-side delivery. The entitlement is checked again at execution time so a
     * subscription change after queuing cannot let a school send external messages.
     */
    @Async
    public void deliverAsync(NotificationModel model, String ccEmail, UUID organizationId) {
        try {
            if (organizationId != null) {
                entitlementService.assertFeatureAllowed(
                        organizationId,
                        PlanEntitlementService.EXTERNAL_NOTIFICATIONS,
                        "external notification delivery");
            }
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
                log.info("-> NOTIFICATION CC: Additional CC recipient added to {}", model.recipientEmail());
            }

        } catch (Exception e) {
            log.error("-> NOTIFICATION FAILURE: Could not execute asynchronous email delivery. Error: {}", e.getMessage(), e);
        }
    }
}