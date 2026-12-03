package com.empuci.school_mgt_system.modules.reportcarddesigner.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** Student-specific assessment for one trait in one term. */
@Entity
@Table(name = "rc_trait_scores")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class RcTraitScore {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "student_profile_id", nullable = false, updatable = false)
    private UUID studentProfileId;

    @Column(name = "term_id", nullable = false, updatable = false)
    private UUID termId;

    @Column(name = "trait_id", nullable = false, updatable = false)
    private UUID traitId;

    @Column(name = "scale_id", nullable = false)
    private UUID scaleId;

    @Column(name = "rating_value", nullable = false, length = 40)
    private String ratingValue;

    @Column(length = 500)
    private String remark;

    @Column(name = "recorded_by", nullable = false)
    private UUID recordedBy;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (recordedAt == null) recordedAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
