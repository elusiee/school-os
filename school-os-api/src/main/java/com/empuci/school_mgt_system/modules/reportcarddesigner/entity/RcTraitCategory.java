package com.empuci.school_mgt_system.modules.reportcarddesigner.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** School-scoped trait category (affective, psychomotor or custom). */
@Entity
@Table(name = "rc_trait_categories")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RcTraitCategory {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 20)
    private String kind;

    @Column(length = 300)
    private String description;

    @Builder.Default
    private int sequence = 0;

    @Builder.Default
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
