package com.empuci.school_mgt_system.modules.transport.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "transport_student_allocations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TransportStudentAllocation {

    public enum Direction { AM, PM }
    public enum ServicePattern { ROUND_TRIP, AM_ONLY, PM_ONLY, ONE_WAY }
    public enum Status { PENDING_APPROVAL, APPROVED, ACTIVE, REJECTED, CANCELLED, EXPIRED, ENDED }
    public enum RequestSource { STAFF, PARENT_REQUEST }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @Column(name = "provider_id")
    private UUID providerId;

    @Column(name = "allocation_group_id", nullable = false)
    private UUID allocationGroupId;

    @Column(name = "student_profile_id", nullable = false)
    private UUID studentProfileId;

    @Column(name = "route_id", nullable = false)
    private UUID routeId;

    @Column(name = "route_revision_id", nullable = false)
    private UUID routeRevisionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private Direction direction;

    @Enumerated(EnumType.STRING)
    @Column(name = "service_pattern", nullable = false, length = 16)
    private ServicePattern servicePattern;

    @Column(name = "pickup_stop_id")
    private UUID pickupStopId;

    @Column(name = "dropoff_stop_id")
    private UUID dropoffStopId;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "service_days", columnDefinition = "smallint[]", nullable = false)
    private Short[] serviceDays;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "is_temporary", nullable = false)
    @Builder.Default
    private Boolean isTemporary = false;

    @Column(name = "override_reason", length = 400)
    private String overrideReason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    @Builder.Default
    private Status status = Status.PENDING_APPROVAL;

    @Enumerated(EnumType.STRING)
    @Column(name = "requested_by_source", nullable = false, length = 20)
    @Builder.Default
    private RequestSource requestedBySource = RequestSource.STAFF;

    @Column(name = "requested_by")
    private UUID requestedBy;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "decision_notes", length = 400)
    private String decisionNotes;

    @Column(name = "idempotency_key", length = 128)
    private String idempotencyKey;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
