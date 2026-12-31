package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hostel_meal_types")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelMealType {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "code", nullable = false, length = 40) private String code;
    @Column(name = "name", nullable = false, length = 100) private String name;
    @Column(name = "description", length = 300) private String description;
    @Column(name = "sort_order", nullable = false) @Builder.Default private Integer sortOrder = 0;
    @Column(name = "is_active", nullable = false) @Builder.Default private Boolean active = true;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (sortOrder == null) sortOrder = 0;
        if (active == null) active = true;
    }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
}
