package com.empuci.school_mgt_system.common.outbox;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "domain_event_outbox",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_domain_outbox_org_idempotency",
                columnNames = {"organization_id", "idempotency_key"}
        )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DomainEventOutbox {

    public enum Status {
        PENDING,
        PROCESSING,
        PUBLISHED,
        FAILED,
        DEAD_LETTER
    }

    public enum ActorSource {
        USER,
        DEVICE,
        SYSTEM
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "branch_id")
    private UUID branchId;

    @Column(name = "domain", nullable = false, length = 40, updatable = false)
    private String domain;

    @Column(name = "event_type", nullable = false, length = 100, updatable = false)
    private String eventType;

    @Column(name = "schema_version", nullable = false, updatable = false)
    @Builder.Default
    private Integer schemaVersion = 1;

    @Column(name = "aggregate_type", nullable = false, length = 80, updatable = false)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, updatable = false)
    private UUID aggregateId;

    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_source", nullable = false, length = 20, updatable = false)
    @Builder.Default
    private ActorSource actorSource = ActorSource.USER;

    @Column(name = "idempotency_key", nullable = false, length = 128, updatable = false)
    private String idempotencyKey;

    @Column(name = "correlation_id", length = 128, updatable = false)
    private String correlationId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb", updatable = false)
    @Builder.Default
    private String payload = "{}";

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private Status status = Status.PENDING;

    @Column(name = "attempt_count", nullable = false)
    @Builder.Default
    private Integer attemptCount = 0;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "locked_by", length = 120)
    private String lockedBy;

    @Column(name = "locked_at")
    private Instant lockedAt;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "published_at")
    private Instant publishedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (recordedAt == null) recordedAt = now;
        if (occurredAt == null) occurredAt = now;
        if (nextAttemptAt == null) nextAttemptAt = now;
        if (status == null) status = Status.PENDING;
        if (schemaVersion == null) schemaVersion = 1;
        if (actorSource == null) actorSource = ActorSource.USER;
        if (attemptCount == null) attemptCount = 0;
        if (payload == null || payload.isBlank()) payload = "{}";
    }
}
