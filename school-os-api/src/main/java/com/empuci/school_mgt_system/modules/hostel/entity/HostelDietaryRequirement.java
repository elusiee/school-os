package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "hostel_dietary_requirements")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelDietaryRequirement {
    public enum RequirementType { ALLERGY, MEDICAL, RELIGIOUS, ETHICAL, PREFERENCE, OTHER }
    public enum Severity { LOW, MODERATE, SEVERE, CRITICAL }

    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "student_profile_id", nullable = false, updatable = false) private UUID studentProfileId;
    @Enumerated(EnumType.STRING) @Column(name = "requirement_type", nullable = false, length = 24) private RequirementType requirementType;
    @Enumerated(EnumType.STRING) @Column(name = "severity", nullable = false, length = 16) @Builder.Default private Severity severity = Severity.MODERATE;
    @Column(name = "summary", nullable = false, length = 150) private String summary;
    @Column(name = "details", columnDefinition = "TEXT") private String details;
    @Column(name = "effective_from", nullable = false) @Builder.Default private LocalDate effectiveFrom = LocalDate.now();
    @Column(name = "effective_to") private LocalDate effectiveTo;
    @Column(name = "is_active", nullable = false) @Builder.Default private Boolean active = true;
    @Column(name = "recorded_by", nullable = false, updatable = false) private UUID recordedBy;
    @Column(name = "updated_by") private UUID updatedBy;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (effectiveFrom == null) effectiveFrom = LocalDate.now();
        if (severity == null) severity = Severity.MODERATE;
        if (active == null) active = true;
    }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
}
