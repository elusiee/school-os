package com.empuci.school_mgt_system.common.idempotency;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "domain_idempotency_operations",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_domain_idempotency_key",
                columnNames = {"organization_id", "domain", "operation_id"}
        )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DomainIdempotencyOperation {

    public enum Status {
        PROCESSING,
        COMPLETED,
        REJECTED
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

    @Column(name = "operation_type", nullable = false, length = 80, updatable = false)
    private String operationType;

    @Column(name = "operation_id", nullable = false, length = 128, updatable = false)
    private String operationId;

    @Column(name = "actor_user_id")
    private UUID actorUserId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "payload_fingerprint", nullable = false, length = 64, updatable = false, columnDefinition = "CHAR(64)")
    private String payloadFingerprint;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private Status status = Status.PROCESSING;

    @Column(name = "response_status")
    private Integer responseStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_body", columnDefinition = "jsonb")
    private String responseBody;

    @Column(name = "resource_id")
    private UUID resourceId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (status == null) status = Status.PROCESSING;
    }
}
