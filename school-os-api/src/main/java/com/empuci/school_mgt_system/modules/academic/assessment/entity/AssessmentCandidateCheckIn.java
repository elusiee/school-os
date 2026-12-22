package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "assessment_candidate_check_ins")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AssessmentCandidateCheckIn {

    @Id
    @Column(name = "candidate_id")
    private UUID candidateId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "candidate_id", nullable = false)
    private AssessmentCandidate candidate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "checked_in_by", nullable = false)
    private User checkedInBy;

    @Column(name = "student_id_card_version")
    private Integer studentIdCardVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_method", nullable = false, length = 24)
    @Builder.Default
    private AssessmentCheckInVerificationMethod verificationMethod = AssessmentCheckInVerificationMethod.ID_CARD;

    @Column(name = "manual_reason", columnDefinition = "text")
    private String manualReason;

    @Column(name = "checked_in_at", nullable = false)
    private OffsetDateTime checkedInAt;
}
