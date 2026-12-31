package com.empuci.school_mgt_system.modules.hostel.entity;

import com.empuci.school_mgt_system.modules.hostel.enums.HostelGenderPolicy;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "hostel_buildings")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelBuilding {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private UUID branchId;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "code", nullable = false, length = 40)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender_policy", nullable = false, length = 16)
    @Builder.Default
    private HostelGenderPolicy genderPolicy = HostelGenderPolicy.MIXED;

    @Column(name = "category_label", length = 60)
    private String categoryLabel;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "accessibility_notes", length = 500)
    private String accessibilityNotes;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean active = true;

    @Column(name = "effective_from", nullable = false)
    @Builder.Default
    private LocalDate effectiveFrom = LocalDate.now();

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "created_by", updatable = false)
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
        updatedAt = now;
        if (effectiveFrom == null) effectiveFrom = LocalDate.now();
        if (active == null) active = true;
        if (genderPolicy == null) genderPolicy = HostelGenderPolicy.MIXED;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
