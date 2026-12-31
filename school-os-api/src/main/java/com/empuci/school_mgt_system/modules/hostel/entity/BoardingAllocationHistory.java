package com.empuci.school_mgt_system.modules.hostel.entity;

import com.empuci.school_mgt_system.modules.hostel.enums.BoardingAllocationHistoryAction;
import com.empuci.school_mgt_system.modules.hostel.enums.BoardingAllocationStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Append-only audit record protected by {@code trg_boarding_allocation_history_append_only}. */
@Entity
@Table(name = "boarding_allocation_history")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class BoardingAllocationHistory {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private UUID branchId;

    @Column(name = "allocation_id", nullable = false, updatable = false)
    private UUID allocationId;

    @Column(name = "student_profile_id", nullable = false, updatable = false)
    private UUID studentProfileId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 32, updatable = false)
    private BoardingAllocationHistoryAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 28, updatable = false)
    private BoardingAllocationStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 28, updatable = false)
    private BoardingAllocationStatus toStatus;

    @Column(name = "from_bed_id", updatable = false)
    private UUID fromBedId;

    @Column(name = "to_bed_id", updatable = false)
    private UUID toBedId;

    @Column(name = "effective_date", updatable = false)
    private LocalDate effectiveDate;

    @Column(name = "reason", columnDefinition = "TEXT", updatable = false)
    private String reason;

    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    @Column(name = "details", columnDefinition = "TEXT", updatable = false)
    private String details;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
