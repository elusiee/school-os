package com.empuci.school_mgt_system.modules.reportcarddesigner.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** A school-scoped report-card template. Built-in templates are materialised per school. */
@Entity
@Table(name = "rc_templates")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RcTemplate {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(name = "built_in_key", length = 60)
    private String builtInKey;

    @Column(name = "base_key", length = 60)
    private String baseKey;

    @Builder.Default
    private boolean active = false;

    @Column(name = "draft_version_number", nullable = false)
    @Builder.Default
    private int draftVersionNumber = 0;

    @Column(name = "active_version_number", nullable = false)
    @Builder.Default
    private int activeVersionNumber = 0;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
