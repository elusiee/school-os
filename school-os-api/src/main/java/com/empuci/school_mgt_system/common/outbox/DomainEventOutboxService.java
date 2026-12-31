package com.empuci.school_mgt_system.common.outbox;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Writes domain events inside the caller's database transaction so events are ONLY visible
 * to dispatchers after the originating domain transaction commits (ADR-06B).
 */
@Service
@RequiredArgsConstructor
public class DomainEventOutboxService {

    private final DomainEventOutboxRepository repository;

    public record EventEnvelope(
            UUID organizationId,
            UUID branchId,
            String domain,
            String eventType,
            int schemaVersion,
            String aggregateType,
            UUID aggregateId,
            UUID actorUserId,
            DomainEventOutbox.ActorSource actorSource,
            String idempotencyKey,
            String correlationId,
            Instant occurredAt,
            String payloadJson
    ) {}

    @Transactional(propagation = Propagation.MANDATORY, transactionManager = "schoolTransactionManager")
    public DomainEventOutbox enqueue(EventEnvelope envelope) {
        if (envelope.organizationId() == null) {
            throw new IllegalArgumentException("organizationId is required for outbox events");
        }
        if (envelope.idempotencyKey() == null || envelope.idempotencyKey().isBlank()) {
            throw new IllegalArgumentException("idempotencyKey is required for outbox events");
        }
        return repository.findByOrganizationIdAndIdempotencyKey(envelope.organizationId(), envelope.idempotencyKey())
                .orElseGet(() -> repository.save(DomainEventOutbox.builder()
                        .organizationId(envelope.organizationId())
                        .branchId(envelope.branchId())
                        .domain(envelope.domain().trim().toUpperCase())
                        .eventType(envelope.eventType().trim().toUpperCase())
                        .schemaVersion(Math.max(1, envelope.schemaVersion()))
                        .aggregateType(envelope.aggregateType().trim().toUpperCase())
                        .aggregateId(envelope.aggregateId())
                        .actorUserId(envelope.actorUserId())
                        .actorSource(envelope.actorSource() == null
                                ? DomainEventOutbox.ActorSource.USER : envelope.actorSource())
                        .idempotencyKey(envelope.idempotencyKey().trim())
                        .correlationId(envelope.correlationId())
                        .occurredAt(envelope.occurredAt() == null ? Instant.now() : envelope.occurredAt())
                        .payload(envelope.payloadJson() == null || envelope.payloadJson().isBlank()
                                ? "{}" : envelope.payloadJson())
                        .status(DomainEventOutbox.Status.PENDING)
                        .build()));
    }
}
