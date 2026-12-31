package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "hostel_meal_plans")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelMealPlan {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "code", nullable = false, length = 40) private String code;
    @Column(name = "name", nullable = false, length = 120) private String name;
    @Column(name = "boarding_category_id") private UUID boardingCategoryId;
    @Column(name = "description", length = 500) private String description;
    @Column(name = "effective_from", nullable = false) @Builder.Default private LocalDate effectiveFrom = LocalDate.now();
    @Column(name = "effective_to") private LocalDate effectiveTo;
    @Column(name = "is_active", nullable = false) @Builder.Default private Boolean active = true;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (effectiveFrom == null) effectiveFrom = LocalDate.now();
        if (active == null) active = true;
    }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
}
