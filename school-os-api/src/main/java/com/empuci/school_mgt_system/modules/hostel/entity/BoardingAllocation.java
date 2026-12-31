package com.empuci.school_mgt_system.modules.hostel.entity;

import com.empuci.school_mgt_system.modules.hostel.enums.BoardingAllocationStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "boarding_allocations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class BoardingAllocation {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private UUID branchId;

    @Column(name = "student_profile_id", nullable = false, updatable = false)
    private UUID studentProfileId;

    @Column(name = "boarding_category_id", nullable = false)
    private UUID boardingCategoryId;

    @Column(name = "building_id", nullable = false)
    private UUID buildingId;

    @Column(name = "room_id", nullable = false)
    private UUID roomId;

    @Column(name = "bed_id", nullable = false)
    private UUID bedId;

    @Column(name = "academic_session_id")
    private UUID academicSessionId;

    @Column(name = "term_id")
    private UUID termId;

    @Column(name = "effective_start_date", nullable = false)
    private LocalDate effectiveStartDate;

    @Column(name = "planned_end_date")
    private LocalDate plannedEndDate;

    @Column(name = "actual_end_date")
    private LocalDate actualEndDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 28)
    @Builder.Default
    private BoardingAllocationStatus status = BoardingAllocationStatus.DRAFT;

    @Column(name = "guardian_auth_required", nullable = false)
    @Builder.Default
    private Boolean guardianAuthRequired = true;

    @Column(name = "guardian_authorised_by_name", length = 150)
    private String guardianAuthorisedByName;

    @Column(name = "guardian_authorised_at")
    private Instant guardianAuthorisedAt;

    @Column(name = "guardian_auth_note", length = 500)
    private String guardianAuthNote;

    @Column(name = "requested_by", updatable = false)
    private UUID requestedBy;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "ended_by")
    private UUID endedBy;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "reason", columnDefinition = "TEXT")
    private String reason;

    @Column(name = "end_reason", columnDefinition = "TEXT")
    private String endReason;

    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    private Long version = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (status == null) status = BoardingAllocationStatus.DRAFT;
        if (guardianAuthRequired == null) guardianAuthRequired = true;
        if (version == null) version = 0L;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
