package com.empuci.school_mgt_system.modules.reportcarddesigner.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Values for a custom section at template-static, term or student-specific scope. */
@Entity
@Table(name = "rc_custom_values")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RcCustomValue {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "section_id", nullable = false)
    private UUID sectionId;

    @Column(name = "scope_type", nullable = false, length = 20)
    private String scopeType;

    @Column(name = "template_version_id")
    private UUID templateVersionId;

    @Column(name = "term_id")
    private UUID termId;

    @Column(name = "student_profile_id")
    private UUID studentProfileId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> values;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        if (updatedAt == null) updatedAt = Instant.now();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
