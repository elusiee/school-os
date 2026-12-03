package com.empuci.school_mgt_system.modules.reportcarddesigner.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** Assigns a template to a school, branch, class or class section. */
@Entity
@Table(name = "rc_template_assignments")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RcTemplateAssignment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "branch_id")
    private UUID branchId;

    @Column(name = "scope_type", nullable = false, length = 20)
    private String scopeType;

    @Column(name = "class_id")
    private UUID classId;

    @Column(name = "class_section_id")
    private UUID classSectionId;

    @Column(name = "template_id", nullable = false)
    private UUID templateId;

    @Builder.Default
    private int priority = 0;

    @Builder.Default
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
