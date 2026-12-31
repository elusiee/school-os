package com.empuci.school_mgt_system.common.outbox;

import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Operational visibility & controlled manual retry for tenant outbox events
 * (PENDING, FAILED, DEAD_LETTER, PUBLISHED) — reuses existing AUDIT_LOG_VIEW
 * and SCHOOL_SETTINGS_UPDATE permissions.
 */
@RestController
@RequestMapping("/admin/outbox")
@RequiredArgsConstructor
public class DomainEventOutboxAdminController {

    public record OutboxEventSummary(
            UUID id, String domain, String eventType, String aggregateType, UUID aggregateId,
            DomainEventOutbox.Status status, int attemptCount, Instant nextAttemptAt,
            String lastError, Instant recordedAt, Instant publishedAt
    ) {}

    private final DomainEventOutboxRepository repository;

    @GetMapping("/events")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'AUDIT_LOG_VIEW')")
    public ResponseEntity<List<OutboxEventSummary>> listEvents(
            @RequestParam(required = false) DomainEventOutbox.Status status) {
        UUID orgId = requireOrg();
        List<DomainEventOutbox> rows = status == null
                ? repository.findTop100ByOrganizationIdOrderByRecordedAtDesc(orgId)
                : repository.findTop100ByOrganizationIdAndStatusOrderByRecordedAtDesc(orgId, status);
        return ResponseEntity.ok(rows.stream().map(e -> new OutboxEventSummary(
                e.getId(), e.getDomain(), e.getEventType(), e.getAggregateType(), e.getAggregateId(),
                e.getStatus(), e.getAttemptCount() == null ? 0 : e.getAttemptCount(),
                e.getNextAttemptAt(), e.getLastError(), e.getRecordedAt(), e.getPublishedAt()
        )).toList());
    }

    @GetMapping("/summary")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'AUDIT_LOG_VIEW')")
    public ResponseEntity<Map<String, Long>> summary() {
        UUID orgId = requireOrg();
        return ResponseEntity.ok(Map.of(
                "PENDING", repository.countByOrganizationIdAndStatus(orgId, DomainEventOutbox.Status.PENDING),
                "FAILED", repository.countByOrganizationIdAndStatus(orgId, DomainEventOutbox.Status.FAILED),
                "DEAD_LETTER", repository.countByOrganizationIdAndStatus(orgId, DomainEventOutbox.Status.DEAD_LETTER),
                "PUBLISHED", repository.countByOrganizationIdAndStatus(orgId, DomainEventOutbox.Status.PUBLISHED)
        ));
    }

    @PostMapping("/events/{eventId}/retry")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    @Transactional(transactionManager = "schoolTransactionManager")
    public ResponseEntity<OutboxEventSummary> retryEvent(@PathVariable UUID eventId) {
        UUID orgId = requireOrg();
        DomainEventOutbox event = repository.findByIdAndOrganizationId(eventId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Outbox event not found"));
        if (event.getStatus() != DomainEventOutbox.Status.FAILED
                && event.getStatus() != DomainEventOutbox.Status.DEAD_LETTER) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only FAILED or DEAD_LETTER events can be queued for retry");
        }
        event.setStatus(DomainEventOutbox.Status.PENDING);
        event.setAttemptCount(0);
        event.setNextAttemptAt(Instant.now());
        event.setLockedBy(null);
        event.setLockedAt(null);
        DomainEventOutbox saved = repository.saveAndFlush(event);
        return ResponseEntity.ok(new OutboxEventSummary(
                saved.getId(), saved.getDomain(), saved.getEventType(), saved.getAggregateType(),
                saved.getAggregateId(), saved.getStatus(), 0, saved.getNextAttemptAt(),
                saved.getLastError(), saved.getRecordedAt(), saved.getPublishedAt()
        ));
    }

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        }
        return orgId;
    }
}
