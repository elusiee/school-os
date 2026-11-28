package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.AnnouncementContentBuilder.PreparedContent;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementAttachment;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementBroadcast;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementDelivery;
import com.empuci.school_mgt_system.common.notification.model.AnnouncementDelivery.DeliveryStatus;
import com.empuci.school_mgt_system.security.TenantContext;
import com.empuci.school_mgt_system.security.BranchContext;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Delivers one claimed broadcast, one recipient at a time, recording every
 * outcome in the delivery ledger as it happens.
 *
 * <p>Not transactional on purpose: sending e-mail can take minutes and must not
 * hold a database transaction open. Every ledger write commits by itself.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnnouncementDeliveryProcessor {

    private final AnnouncementBroadcastRepository broadcastRepository;
    private final AnnouncementDeliveryRepository deliveryRepository;
    private final AnnouncementAttachmentRepository attachmentRepository;
    private final AnnouncementDeliveryPlanner planner;
    private final AnnouncementContentBuilder contentBuilder;
    private final AnnouncementClaimService claimService;
    private final PhoneGatewayClient phoneGateway;
    private final TenantNotificationSettingsService settingsService;
    private final InternalNotificationRepository internalNotificationRepository;
    private final PlanEntitlementService planEntitlementService;

    @Value("${app.notifications.worker.lease-minutes:5}")
    private long leaseMinutes;

    private record LoadedAttachment(String fileName, String contentType, byte[] bytes) {}

    /**
     * @throws AnnouncementClaimLostException      this worker no longer owns the broadcast
     * @throws AnnouncementDeliveryException       permanent problem, do not retry
     */
    public DeliverySummary process(UUID broadcastId, UUID claimToken, BooleanSupplier stopRequested) {
        AnnouncementBroadcast broadcast = broadcastRepository.findForDelivery(broadcastId)
                .orElseThrow(() -> new AnnouncementClaimLostException(
                        "Broadcast " + broadcastId + " no longer exists"));

        if (broadcast.getDispatchStatus() != AnnouncementBroadcast.BroadcastStatus.PROCESSING
                || !claimToken.equals(broadcast.getClaimToken())) {
            throw new AnnouncementClaimLostException(
                    "Broadcast " + broadcastId + " is no longer claimed by this worker");
        }

        // 💡 THE FIX: Extract identifiers from the broadcast and explicitly seed the background thread context
        if (broadcast.getOrganization() != null) {
            TenantContext.setOrganizationId(broadcast.getOrganization().getId());
        }
        if (broadcast.getBranch() != null) {
            BranchContext.setBranchId(broadcast.getBranch().getId());
        }

        UUID organizationId = broadcast.getOrganization() == null ? null : broadcast.getOrganization().getId();
        if (organizationId != null) {
            planEntitlementService.assertFeatureAllowed(
                    organizationId,
                    PlanEntitlementService.EXTERNAL_NOTIFICATIONS,
                    "external notification delivery");
        }

        try {
            PreparedContent content = contentBuilder.build(broadcast);
            planner.planIfAbsent(broadcast);

            List<AnnouncementDelivery> work = deliveryRepository
                    .findAllByBroadcastIdAndStatusNotOrderByCreatedAtAsc(broadcastId, DeliveryStatus.SENT);

            boolean needsAttachments = work.stream()
                    .anyMatch(d -> d.getChannel() == com.empuci.school_mgt_system.common.notification.dto.MessageChannel.EMAIL);
            List<LoadedAttachment> attachments = needsAttachments
                    ? loadAttachments(broadcastId)
                    : List.of();

            long renewEveryMillis = Math.max(10_000L, leaseMinutes * 60_000L / 3);
            long lastRenew = System.currentTimeMillis();

            for (AnnouncementDelivery delivery : work) {
                if (stopRequested.getAsBoolean()) {
                    log.info("Announcement {}: stop requested, leaving the rest for the next pass", broadcastId);
                    break;
                }

                if (System.currentTimeMillis() - lastRenew >= renewEveryMillis) {
                    if (!claimService.renewClaim(broadcastId, claimToken)) {
                        throw new AnnouncementClaimLostException(
                                "Lost the lease on broadcast " + broadcastId + " while delivering");
                    }
                    lastRenew = System.currentTimeMillis();
                }

                deliverOne(broadcast, delivery, content, attachments);
            }

            return new DeliverySummary(
                    deliveryRepository.countByBroadcastIdAndStatus(broadcastId, DeliveryStatus.SENT),
                    deliveryRepository.countByBroadcastIdAndStatus(broadcastId, DeliveryStatus.FAILED),
                    deliveryRepository.countByBroadcastIdAndStatus(broadcastId, DeliveryStatus.PENDING)
            );
        } finally {
            // 💡 CRITICAL SANITIZATION: Wipe the thread memory clean to prevent cross-tenant data pollution
            TenantContext.clear();
            BranchContext.clear();
        }
    }

    private void deliverOne(
            AnnouncementBroadcast broadcast,
            AnnouncementDelivery delivery,
            PreparedContent content,
            List<LoadedAttachment> attachments
    ) {
        String provider;
        try {
            provider = switch (delivery.getChannel()) {
                case EMAIL -> {
                    sendEmail(delivery.getRecipient(), content, attachments);
                    yield "SMTP";
                }
                case SMS, WHATSAPP -> phoneGateway.send(
                        delivery.getChannel(), delivery.getRecipient(), content.textMessage());
                case IN_APP -> {
                    saveInApp(broadcast, delivery.getRecipient(), content);
                    yield "IN_APP";
                }
                case ALL -> throw new IllegalStateException("ALL is not a delivery channel");
            };
        } catch (Exception e) {
            String error = truncate(describe(e));
            log.warn("Announcement {}: {} delivery to {} failed: {}",
                    broadcast.getId(), delivery.getChannel(), delivery.getRecipient(), error);
            record(delivery, DeliveryStatus.FAILED, error, null, null);
            return;
        }

        record(delivery, DeliveryStatus.SENT, null, provider, Instant.now());
    }

    /** A ledger write must never abort the pass: the message is already out. */
    private void record(
            AnnouncementDelivery delivery,
            DeliveryStatus status,
            String error,
            String provider,
            Instant sentAt
    ) {
        try {
            deliveryRepository.recordAttempt(
                    delivery.getId(), status, error, provider, sentAt, Instant.now());
        } catch (Exception e) {
            log.error("Could not record {} for delivery {}: {}",
                    status, delivery.getId(), e.getMessage(), e);
        }
    }

    private void sendEmail(String to, PreparedContent content, List<LoadedAttachment> attachments)
            throws Exception {
        // 1. Resolve the tenant configurations and dynamic sender for the current execution thread context
        JavaMailSender mailSender = settingsService.getDynamicMailSender();
        Map<String, String> emailSettings = settingsService.getSettingsForGroup("EMAIL");

        // 2. Safely read tenant organizational identifiers instead of pulling from global platform properties
        String fromAddress = emailSettings.get("SMTP_FROM_ADDRESS");
        String replyAddress = emailSettings.get("SMTP_REPLY_TO_ADDRESS");

        if (fromAddress == null || fromAddress.isBlank()) {
            throw new AnnouncementDeliveryException("Tenant configuration parameter 'SMTP_FROM_ADDRESS' is missing.");
        }

        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper =
                new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());

        helper.setFrom(fromAddress);
        if (replyAddress != null && !replyAddress.isBlank()) {
            helper.setReplyTo(replyAddress);
        } else {
            helper.setReplyTo(fromAddress);
        }

        helper.setTo(to);
        helper.setSubject(content.subject());
        helper.setText(content.emailBody() == null ? "" : content.emailBody(), content.emailIsHtml());

        for (LoadedAttachment attachment : attachments) {
            helper.addAttachment(
                    attachment.fileName(),
                    new ByteArrayResource(attachment.bytes()),
                    attachment.contentType());
        }

        mailSender.send(message);
    }

    private void saveInApp(AnnouncementBroadcast broadcast, String role, PreparedContent content) {
        String title = content.title() == null || content.title().isBlank()
                ? "Announcement"
                : content.title();

        internalNotificationRepository.save(InternalNotificationEntity.builder()
                .organization(broadcast.getOrganization())
                .branch(broadcast.getBranch())
                .title(title.length() > 255 ? title.substring(0, 255) : title)
                .message(content.textMessage())
                .targetRole(role)
                .isRead(false)
                .build());
    }
    private List<LoadedAttachment> loadAttachments(UUID broadcastId) {
        return attachmentRepository.findAllByBroadcastIdOrderByCreatedAtAsc(broadcastId).stream()
                .map((AnnouncementAttachment a) ->
                        new LoadedAttachment(a.getFileName(), a.getContentType(), a.getContent()))
                .toList();
    }
    private static String describe(Exception e) {
        String message = e.getMessage();
        return (message == null || message.isBlank())
                ? e.getClass().getSimpleName()
                : e.getClass().getSimpleName() + ": " + message;
    }
    private static String truncate(String value) {
        return value.length() > 1000 ? value.substring(0, 1000) : value;
    }
}