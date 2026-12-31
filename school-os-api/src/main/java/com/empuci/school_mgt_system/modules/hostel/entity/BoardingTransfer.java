package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Append-only transfer record protected by {@code trg_boarding_transfers_append_only}. */
@Entity
@Table(name = "boarding_transfers")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class BoardingTransfer {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private UUID branchId;

    @Column(name = "student_profile_id", nullable = false, updatable = false)
    private UUID studentProfileId;

    @Column(name = "from_allocation_id", nullable = false, updatable = false)
    private UUID fromAllocationId;

    @Column(name = "to_allocation_id", nullable = false, updatable = false)
    private UUID toAllocationId;

    @Column(name = "from_bed_id", nullable = false, updatable = false)
    private UUID fromBedId;

    @Column(name = "to_bed_id", nullable = false, updatable = false)
    private UUID toBedId;

    @Column(name = "transfer_date", nullable = false, updatable = false)
    private LocalDate transferDate;

    @Column(name = "reason", nullable = false, columnDefinition = "TEXT", updatable = false)
    private String reason;

    @Column(name = "transferred_by", nullable = false, updatable = false)
    private UUID transferredBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
