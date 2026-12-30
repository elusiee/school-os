package com.empuci.school_mgt_system.modules.organization.entity;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidateCodeFormat;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.dialect.type.PostgreSQLEnumJdbcType;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "organizations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Organization {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(name = "address", length = 500)
    private String address;

    @Column(name = "phone", length = 50)
    private String phone;


    @Column(name = "email", length = 255)
    private String email;


    @Column(nullable = false, unique = true)
    private String slug;

    @Column(name = "has_branches")
    private Boolean hasBranches;

    @Column(name = "default_branch_id")
    private UUID defaultBranchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "candidate_access_code_format", nullable = false, length = 16)
    @Builder.Default
    private AssessmentCandidateCodeFormat candidateAccessCodeFormat =
            AssessmentCandidateCodeFormat.ALPHANUMERIC;

    @Column(name = "candidate_access_code_length", nullable = false)
    @Builder.Default
    private Integer candidateAccessCodeLength = 6;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(name = "subscription_tier", nullable = false, columnDefinition = "subscription_tier_enum")
    private SubscriptionTier subscriptionTier;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "branding_config", columnDefinition = "jsonb")
    private Map<String, Object> brandingConfig;

    /** Per-school reCAPTCHA toggle; effective only when the platform flag allows it. */
    @Column(name = "recaptcha_enabled", nullable = false)
    @Builder.Default
    private Boolean recaptchaEnabled = false;

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(name = "lifecycle_status", nullable = false, columnDefinition = "organization_lifecycle_status")
    @Builder.Default
    private OrganizationLifecycleStatus lifecycleStatus = OrganizationLifecycleStatus.ACTIVE;

    @Column(name = "deletion_requested_at")
    private Instant deletionRequestedAt;

    @Column(name = "deletion_scheduled_for")
    private Instant deletionScheduledFor;

    /** The school user or platform admin who asked for the deletion. Never exposed in tenant responses. */
    @Column(name = "deletion_requested_by")
    private UUID deletionRequestedBy;

    @Column(name = "deletion_reason", length = 500)
    private String deletionReason;

    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @OneToMany(mappedBy = "organization", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    @Builder.Default
    private List<Branch> branches = new ArrayList<>();

    @OneToMany(mappedBy = "organization", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    @Builder.Default
    private List<Classes> classes = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
        if (this.subscriptionTier == null) this.subscriptionTier = SubscriptionTier.BASIC;
        if (this.candidateAccessCodeFormat == null) {
            this.candidateAccessCodeFormat = AssessmentCandidateCodeFormat.ALPHANUMERIC;
        }
        if (this.candidateAccessCodeLength == null) this.candidateAccessCodeLength = 6;
        if (this.lifecycleStatus == null) this.lifecycleStatus = OrganizationLifecycleStatus.ACTIVE;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
