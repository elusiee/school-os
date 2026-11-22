package com.empuci.school_mgt_system.modules.admin.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Catalog entry for a restriction that can be attached to a plan.
 * type is LIMIT (numeric value) or FLAG (true/false). A new restriction only
 * needs a row here plus an assignment on a plan; no plan schema change.
 */
@Entity
@Table(name = "plan_resources")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlanResource {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 80)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(nullable = false, length = 20)
    private String type;

    @Column(length = 30)
    private String unit;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "default_value", length = 80)
    private String defaultValue;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
