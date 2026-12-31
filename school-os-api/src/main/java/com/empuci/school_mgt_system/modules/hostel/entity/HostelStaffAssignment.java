package com.empuci.school_mgt_system.modules.hostel.entity;

import com.empuci.school_mgt_system.modules.hostel.enums.HostelStaffRoleLabel;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "hostel_staff_assignments")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelStaffAssignment {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private UUID branchId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "building_id", nullable = false, updatable = false)
    private UUID buildingId;

    @Column(name = "block_id", updatable = false)
    private UUID blockId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role_label", nullable = false, length = 40)
    @Builder.Default
    private HostelStaffRoleLabel roleLabel = HostelStaffRoleLabel.WARDEN;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean active = true;

    @Column(name = "assigned_by", updatable = false)
    private UUID assignedBy;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (active == null) active = true;
        if (roleLabel == null) roleLabel = HostelStaffRoleLabel.WARDEN;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
