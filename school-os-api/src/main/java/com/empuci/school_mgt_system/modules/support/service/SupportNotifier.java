package com.empuci.school_mgt_system.modules.support.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.support.entity.SupportTicket;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.util.List;
import java.util.UUID;

/**
 * Support notifications.
 *
 * - In-app notifications are rows written in the SAME transaction as the ticket
 *   change, so they exist if and only if the change was committed.
 * - E-mails are published as an event and only sent AFTER the transaction
 *   commits (see {@link SupportEmailDispatcher}); a rolled-back or retried
 *   transaction therefore never sends mail, and a mail failure can never undo
 *   or corrupt a ticket.
 *
 * Messages carry the ticket reference, subject and a one-line summary only.
 * Message bodies and internal notes are never put in a notification.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SupportNotifier {

    public record PendingEmail(String to, String subject, String headline, String summaryHtml, String schoolName) {}

    public record EmailBatch(List<PendingEmail> emails) {}

    private final InternalNotificationRepository inAppRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final SupportDirectory directory;
    private final ApplicationEventPublisher events;

    /** Optional shared support mailbox that is told about new tickets / customer replies with no agent. */
    @Value("${app.support.inbox-email:}")
    private String inboxEmail;

    /** In-app + e-mail to the person who opened the ticket. */
    public void toCustomer(SupportTicket t, String headline, String summary) {
        try {
            Organization org = organizationRepository.getReferenceById(t.getOrganizationId());

            inAppRepository.save(InternalNotificationEntity.builder()
                    .organization(org)
                    .branch(null)                       // visible in whichever branch the user is working in
                    .targetUser(userRepository.getReferenceById(t.getCreatedBy()))
                    .title(cut(headline + " (" + t.getTicketNumber() + ")", 255))
                    .message(summary)
                    .isRead(false)
                    .build());

            directory.userEmail(t.getCreatedBy()).ifPresent(email ->
                    publish(email, t, headline, summary, schoolName(t)));
        } catch (RuntimeException e) {
            // Notifications are best effort; they must never fail the ticket operation.
            log.warn("Support notification to customer failed for ticket {}: {}", t.getTicketNumber(), e.getMessage());
        }
    }

    /** E-mail to the assigned agent, or to the shared inbox when nobody is assigned. */
    public void toSupportTeam(SupportTicket t, String headline, String summary) {
        try {
            String to = t.getAssignedTo() != null
                    ? directory.adminEmail(t.getAssignedTo()).orElse(null)
                    : null;
            if (to == null && inboxEmail != null && !inboxEmail.isBlank()) {
                to = inboxEmail.trim();
            }
            if (to != null) {
                publish(to, t, headline, summary, "Support");
            }
        } catch (RuntimeException e) {
            log.warn("Support notification to support team failed for ticket {}: {}", t.getTicketNumber(), e.getMessage());
        }
    }

    /** E-mail to a specific platform agent (assignment). */
    public void toAgent(SupportTicket t, UUID agentId, String headline, String summary) {
        try {
            directory.adminEmail(agentId).ifPresent(email -> publish(email, t, headline, summary, "Support"));
        } catch (RuntimeException e) {
            log.warn("Support notification to agent failed for ticket {}: {}", t.getTicketNumber(), e.getMessage());
        }
    }

    private void publish(String to, SupportTicket t, String headline, String summary, String schoolName) {
        String subject = cut(headline + " (" + t.getTicketNumber() + ")", 200);
        String html = "<p><strong>" + HtmlUtils.htmlEscape(t.getTicketNumber()) + "</strong> &ndash; "
                + HtmlUtils.htmlEscape(t.getSubject()) + "</p><p>" + HtmlUtils.htmlEscape(summary) + "</p>"
                + "<p>Please sign in to the portal to read the full conversation.</p>";
        events.publishEvent(new EmailBatch(List.of(
                new PendingEmail(to, subject, headline, html, schoolName))));
    }

    private String schoolName(SupportTicket t) {
        return organizationRepository.findById(t.getOrganizationId())
                .map(Organization::getName)
                .orElse("School Management System");
    }

    private static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
