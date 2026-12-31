package com.empuci.school_mgt_system.modules.hostel.entity;

import com.empuci.school_mgt_system.modules.hostel.enums.BoardingCategoryType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "boarding_categories")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class BoardingCategory {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "branch_id", updatable = false)
    private UUID branchId;

    @Column(name = "code", nullable = false, length = 40)
    private String code;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "category_type", nullable = false, length = 24)
    private BoardingCategoryType categoryType;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "requires_guardian_authorisation", nullable = false)
    @Builder.Default
    private Boolean requiresGuardianAuthorisation = true;

    @Column(name = "requires_planned_end_date", nullable = false)
    @Builder.Default
    private Boolean requiresPlannedEndDate = false;

    @Column(name = "max_duration_days")
    private Integer maxDurationDays;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean active = true;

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
        if (requiresGuardianAuthorisation == null) requiresGuardianAuthorisation = true;
        if (requiresPlannedEndDate == null) requiresPlannedEndDate = false;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
