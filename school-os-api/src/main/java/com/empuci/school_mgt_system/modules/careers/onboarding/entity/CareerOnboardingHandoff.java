package com.empuci.school_mgt_system.modules.careers.onboarding.entity;

import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplication;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOffer;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "career_onboarding_handoff")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CareerOnboardingHandoff {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "offer_id", nullable = false, unique = true)
    private CareerOffer offer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private CareerApplication application;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "candidate_id", nullable = false)
    private CareerCandidateAccount candidate;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_id", nullable = false)
    private CareerOnboardingTemplate template;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_version_id", nullable = false)
    private CareerOnboardingTemplateVersion templateVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    @Builder.Default
    private OnboardingHandoffStatus status = OnboardingHandoffStatus.PENDING;

    @Column(name = "snapshot_role_title", nullable = false, length = 255)
    private String snapshotRoleTitle;

    @Column(name = "snapshot_employment_type", nullable = false, length = 80)
    private String snapshotEmploymentType;

    @Column(name = "snapshot_compensation_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal snapshotCompensationAmount;

    @Column(name = "snapshot_currency", nullable = false, length = 10)
    private String snapshotCurrency;

    @Column(name = "snapshot_payment_frequency", nullable = false, length = 80)
    private String snapshotPaymentFrequency;

    @Column(name = "snapshot_proposed_start_date", nullable = false)
    private LocalDate snapshotProposedStartDate;

    @Column(name = "snapshot_candidate_terms", nullable = false, columnDefinition = "TEXT")
    private String snapshotCandidateTerms;

    @Column(name = "cancelled_reason", columnDefinition = "TEXT")
    private String cancelledReason;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by_user_id")
    private User cancelledByUser;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_user_id")
    private User approvedByUser;

    @Column(name = "approval_notes", columnDefinition = "TEXT")
    private String approvalNotes;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
