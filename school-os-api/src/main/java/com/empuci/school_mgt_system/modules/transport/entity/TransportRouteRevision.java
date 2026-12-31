package com.empuci.school_mgt_system.modules.transport.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "transport_route_revisions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TransportRouteRevision {

    public enum Status { DRAFT, PUBLISHED, SUPERSEDED, ARCHIVED }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @Column(name = "route_id", nullable = false)
    private UUID routeId;

    @Column(name = "revision_number", nullable = false)
    private Integer revisionNumber;

    @Column(length = 120)
    private String label;

    @Column(name = "summary_notes", length = 500)
    private String summaryNotes;

    @Column(name = "seat_capacity", nullable = false)
    private Integer seatCapacity;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Status status = Status.DRAFT;

    @Column(name = "is_locked_by_trip", nullable = false)
    @Builder.Default
    private Boolean isLockedByTrip = false;

    @Column(name = "trip_reference_count", nullable = false)
    @Builder.Default
    private Integer tripReferenceCount = 0;

    @Column(name = "published_by")
    private UUID publishedBy;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "created_by")
    private UUID createdBy;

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
