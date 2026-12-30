package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "assessment_device_leases")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentDeviceLease {

    @Id
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "computer_id", nullable = false)
    private AssessmentComputer computer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private AssessmentSession session;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "candidate_id", nullable = false)
    private AssessmentCandidate candidate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AssessmentDeviceLeaseStatus status;

    @Column(name = "assignment_reason", columnDefinition = "text")
    private String assignmentReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_by", nullable = false)
    private User assignedBy;

    @CreationTimestamp
    @Column(name = "assigned_at", updatable = false, nullable = false)
    private OffsetDateTime assignedAt;

    @Column(name = "access_code_hash", length = 64)
    private String accessCodeHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_code_format", length = 16)
    private AssessmentCandidateCodeFormat accessCodeFormat;

    @Column(name = "access_code_length")
    private Integer accessCodeLength;

    @Column(name = "access_code_expires_at")
    private OffsetDateTime accessCodeExpiresAt;

    @Column(name = "access_code_issued_at")
    private OffsetDateTime accessCodeIssuedAt;

    @Column(name = "access_code_redeemed_at")
    private OffsetDateTime accessCodeRedeemedAt;

    @Column(name = "practice_mode")
    private Boolean practiceMode;

    @Column(name = "candidate_token_hash", length = 64)
    private String candidateTokenHash;

    @Column(name = "candidate_token_expires_at")
    private OffsetDateTime candidateTokenExpiresAt;

    @Column(name = "submission_reference")
    private UUID submissionReference;

    @Column(name = "submission_confirmed_at")
    private OffsetDateTime submissionConfirmedAt;

    @Column(name = "release_confirmed_at")
    private OffsetDateTime releaseConfirmedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "released_by")
    private User releasedBy;

    @Column(name = "release_reason", columnDefinition = "text")
    private String releaseReason;

    @Column(name = "cleanup_nonce_hash", length = 64)
    private String cleanupNonceHash;

    @Column(name = "cleanup_nonce_expires_at")
    private OffsetDateTime cleanupNonceExpiresAt;

    @Column(name = "cleanup_required_at")
    private OffsetDateTime cleanupRequiredAt;

    @Column(name = "cleanup_completed_at")
    private OffsetDateTime cleanupCompletedAt;

    @Column(name = "last_heartbeat_at")
    private OffsetDateTime lastHeartbeatAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
