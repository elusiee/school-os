package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsContactRequest;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsContactOutbox;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsContactOutboxRepository;
import com.empuci.school_mgt_system.security.RecaptchaService;
import com.empuci.school_mgt_system.security.ratelimit.RateLimitBucketStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CmsContactService {

    private final RecaptchaService recaptchaService;
    private final CmsContactOutboxRepository outboxRepository;
    private final RateLimitBucketStore rateLimitBucketStore;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${app.contact.recipient-email:}")
    private String recipientEmail;

    @Value("${app.contact.rate-limit-window-seconds:3600}")
    private int rateLimitWindowSeconds;

    @Value("${app.contact.rate-limit-max-requests:5}")
    private int rateLimitMaxRequests;

    @Value("${app.contact.max-delivery-attempts:5}")
    private int maxDeliveryAttempts;

    private static final String EXPECTED_ACTION = "contact_form";

    public ContactSubmissionResult submit(CmsContactRequest req, String remoteIp) {
        // reCAPTCHA verification
        if (!recaptchaService.verify(req.recaptchaToken(), EXPECTED_ACTION, remoteIp)) {
            throw new com.empuci.school_mgt_system.common.exception.RecaptchaVerificationException(
                    "reCAPTCHA verification failed");
        }

        // Redis-backed rate limit by IP + email
        String key = (remoteIp != null ? remoteIp : "unknown") + ":" + (req.email() != null ? req.email() : "anon");
        RateLimitBucketStore.Decision decision = rateLimitBucketStore.consume(List.of(
                new RateLimitBucketStore.Bucket("contact:" + key, rateLimitMaxRequests,
                        Duration.ofSeconds(rateLimitWindowSeconds))
        ));
        if (!decision.allowed()) {
            throw new IllegalStateException("Too many contact requests. Try again later.");
        }

        // Build email body (never exposes SMTP config to client)
        Map<String, Object> vars = new LinkedHashMap<>();
        if (req.name() != null) vars.put("name", req.name());
        if (req.email() != null) vars.put("email", req.email());
        if (req.school() != null) vars.put("school", req.school());
        if (req.enquiryType() != null) vars.put("enquiryType", req.enquiryType());
        if (req.message() != null) vars.put("message", req.message());
        if (req.phone() != null) vars.put("phone", req.phone());
        if (req.numberOfStudents() != null) vars.put("numberOfStudents", req.numberOfStudents());
        if (req.numberOfBranches() != null) vars.put("numberOfBranches", req.numberOfBranches());
        if (req.role() != null) vars.put("role", req.role());
        if (req.preferredContactMethod() != null) vars.put("preferredContactMethod", req.preferredContactMethod());

        String bodyText = vars.entrySet().stream()
                .map(e -> e.getKey() + ": " + e.getValue())
                .reduce((a, b) -> a + "\n" + b)
                .orElse("");

        if (recipientEmail == null || recipientEmail.isBlank()) {
            log.error("Contact form recipient email is not configured (app.contact.recipient-email)");
            throw new IllegalStateException("Contact form is not configured");
        }

        // Persist to outbox (PENDING) within the submission transaction
        CmsContactOutbox outbox = CmsContactOutbox.pending(
                recipientEmail,
                "New website contact form submission",
                bodyText,
                maxDeliveryAttempts
        );
        outboxRepository.saveAndFlush(outbox);

        // Publish delivery event (sent after commit)
        eventPublisher.publishEvent(new CmsContactDeliveryEvent(this, outbox.getId()));

        log.info("Contact form submitted from {} ({}), queued for delivery (outbox={})",
                req.email(), remoteIp, outbox.getId());

        return new ContactSubmissionResult(outbox.getId(), "ACCEPTED");
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public ContactSubmissionResult getSubmissionStatus(UUID outboxId) {
        var entry = outboxRepository.findById(outboxId)
                .orElseThrow(() -> new IllegalArgumentException("Submission not found: " + outboxId));
        return new ContactSubmissionResult(outboxId, entry.getStatus());
    }

    /** Result returned to the public client: acceptance vs delivery status. */
    public record ContactSubmissionResult(UUID outboxId, String status) {}
}
