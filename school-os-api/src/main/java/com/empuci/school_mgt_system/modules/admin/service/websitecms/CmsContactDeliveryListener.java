package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsContactOutbox;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsContactOutboxRepository;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class CmsContactDeliveryListener {

    private final CmsContactOutboxRepository outboxRepository;
    private final JavaMailSender mailSender;

    @Value("${app.contact.recipient-email:}")
    private String recipientEmail;

    @Value("${app.contact.retry-delay-ms:60000}")
    private long retryDelayMs;

    @Value("${app.contact.max-delivery-attempts:5}")
    private int maxDeliveryAttempts;

    /**
     * Delivers a contact-form e-mail after the submission transaction commits.
     * Delivery failures are recorded in the outbox for retry; they never roll back
     * the submission itself.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDeliveryRequested(CmsContactDeliveryEvent event) {
        deliver(event.getOutboxId());
    }

    /**
     * Scheduled retry for pending or failed-but-retryable outbox entries.
     * Runs every 60 seconds.
     */
    @Scheduled(fixedDelayString = "${app.contact.retry-delay-ms:60000}")
    public void retryPending() {
        List<CmsContactOutbox> retryable = outboxRepository.findRetryable();
        for (var entry : retryable) {
            deliver(entry.getId());
        }
    }

    private void deliver(UUID outboxId) {
        CmsContactOutbox entry = outboxRepository.findById(outboxId).orElse(null);
        if (entry == null || !entry.canRetry()) {
            return;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            try {
                MimeMessageHelper helper = new MimeMessageHelper(message,
                        MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                        StandardCharsets.UTF_8.name());
                helper.setTo(entry.getRecipientEmail());
                helper.setSubject(entry.getSubject());
                helper.setText(entry.getBodyText(), true);
                helper.setFrom(recipientEmail);
            } catch (MessagingException e) {
                throw new MailException("Failed to prepare mail message: " + e.getMessage()) {
                };
            }
            mailSender.send(message);

            entry.setStatus("SENT");
            entry.setAttemptCount(entry.getAttemptCount() + 1);
            outboxRepository.saveAndFlush(entry);
            log.info("Contact outbox {} delivered successfully", outboxId);
        } catch (MailException e) {
            String message = e.getMessage() != null ? e.getMessage() : "unknown mail error";
            log.warn("Contact outbox {} delivery failed (attempt {}/{}): {}",
                    outboxId, entry.getAttemptCount() + 1, maxDeliveryAttempts, message);
            entry.setAttemptCount(entry.getAttemptCount() + 1);
            entry.setLastError(message);
            if (!entry.canRetry()) {
                entry.setStatus("FAILED");
                log.warn("Contact outbox {} marked FAILED after {} attempts", outboxId, maxDeliveryAttempts);
            } else {
                entry.setStatus("PENDING");
            }
            outboxRepository.saveAndFlush(entry);
        }
    }
}
