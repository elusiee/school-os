package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentAggregationPolicy;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentDeliveryMode;
import com.empuci.school_mgt_system.modules.grading.entity.StudentScore;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.grading.repository.StudentScoreRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CbtScoreTransferService {

    private final AssessmentAttemptRepository attemptRepository;
    private final AssessmentAttemptResultRepository resultRepository;
    private final AssessmentSessionClassRepository sessionClassRepository;
    private final AssessmentCbtScoreTransferRepository transferRepository;
    private final StudentScoreRepository scoreRepository;
    private final AssessmentConfigRepository assessmentConfigRepository;
    private final ScheduleAccessService access;

    @Transactional
    public StudentScore transfer(UUID attemptId) {
        User actor = access.currentActor();
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();

        AssessmentAttempt attempt = attemptRepository
                .findByIdAndOrganizationIdAndBranchId(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("CBT attempt not found."));
        if (attempt.getStatus() == AssessmentAttemptStatus.IN_PROGRESS
                || attempt.getStatus() == AssessmentAttemptStatus.RESET
                || attempt.getStatus() == AssessmentAttemptStatus.ABANDONED) {
            throw new ConflictException("Only submitted CBT attempts can be transferred.");
        }
        if (Boolean.TRUE.equals(attemptIsPractice(attempt))) {
            throw new ConflictException("Practice attempts cannot create official scores.");
        }

        AssessmentAttemptResult result = resultRepository.findByAttemptId(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Approved CBT result not found."));
        if (result.getStatus() != AssessmentAttemptResultStatus.APPROVED
                && result.getStatus() != AssessmentAttemptResultStatus.PUBLISHED) {
            throw new ConflictException("The CBT result must be approved before score transfer.");
        }

        String transferKey = transferKey(attemptId, result.getId());
        var existingTransfer = transferRepository.findByTransferKey(transferKey);
        if (existingTransfer.isPresent()) {
            return scoreRepository.findById(existingTransfer.get().getStudentScoreId())
                    .orElseThrow(() -> new ResourceNotFoundException("Transferred score not found."));
        }

        AssessmentSession session = attempt.getSession();
        AssessmentCandidate candidate = attempt.getCandidate();
        StudentProfile student = candidate.getStudentProfile();
        AssessmentSessionClass mapping = sessionClassRepository.findBySessionId(session.getId()).stream()
                .filter(link -> link.getAssessmentConfig() != null)
                .filter(link -> link.getDeliveryModeSnapshot() == AssessmentDeliveryMode.CBT)
                .filter(link -> link.getAggregationPolicySnapshot() == AssessmentAggregationPolicy.SINGLE)
                .filter(link -> student.getCurrentClassSection() != null
                        && link.getClassSection().getId().equals(student.getCurrentClassSection().getId()))
                .findFirst()
                .orElseThrow(() -> new ConflictException(
                        "The sitting does not have an exact CBT/SINGLE mapping for this candidate."));

        AssessmentConfig config = assessmentConfigRepository.findById(mapping.getAssessmentConfig().getId())
                .filter(value -> Boolean.TRUE.equals(value.getIsLocked()))
                .filter(value -> value.getOrganization() != null
                        && organizationId.equals(value.getOrganization().getId()))
                .filter(value -> value.getBranch() != null
                        && branchId.equals(value.getBranch().getId()))
                .orElseThrow(() -> new ConflictException(
                        "The CBT result does not map to a locked assessment component."));

        var existingScore = scoreRepository.findByStudentProfileIdAndAssessmentConfigId(
                student.getId(), config.getId());
        if (existingScore.isPresent()) {
            StudentScore score = existingScore.get();
            if (transferKey.equals(score.getCbtTransferKey())) {
                return score;
            }
            if (Boolean.TRUE.equals(score.getSubmitted())) {
                throw new ConflictException("A submitted score already exists for this assessment component.");
            }
            throw new ConflictException(
                    "A different draft score exists for this assessment component; CBT transfer will not overwrite it.");
        }

        BigDecimal transferred = scaleToConfig(result.getTotalAwarded(),
                result.getTotalMaximum(), config.getMaxScore());
        StudentScore score = StudentScore.builder()
                .studentProfile(student)
                .assessmentConfig(config)
                .classSection(student.getCurrentClassSection())
                .scoreEarned(transferred)
                .recordedBy(actor.getId())
                .recordedAt(Instant.now())
                .updatedAt(Instant.now())
                .submitted(false)
                .build();
        score.setCbtAttemptId(attemptId);
        score.setCbtResultId(result.getId());
        score.setCbtTransferKey(transferKey);
        score = scoreRepository.save(score);

        AssessmentCbtScoreTransfer transfer = new AssessmentCbtScoreTransfer();
        transfer.setId(UUID.randomUUID());
        transfer.setOrganizationId(organizationId);
        transfer.setBranchId(branchId);
        transfer.setAttemptId(attemptId);
        transfer.setResultId(result.getId());
        transfer.setStudentScoreId(score.getId());
        transfer.setAssessmentConfigId(config.getId());
        transfer.setClassSectionId(student.getCurrentClassSection().getId());
        transfer.setTransferKey(transferKey);
        transfer.setTransferredMarks(transferred);
        transfer.setTransferredMaximum(config.getMaxScore());
        transfer.setTransferredBy(actor.getId());
        transferRepository.save(transfer);
        return score;
    }

    private Boolean attemptIsPractice(AssessmentAttempt attempt) {
        // V106 adds is_practice. A JDBC-free JPA fallback is avoided here:
        // repository entity mapping will expose the field after migration.
        return attempt.getIsPractice();
    }

    private BigDecimal scaleToConfig(
            BigDecimal awarded, BigDecimal maximum, BigDecimal configMaximum) {
        if (awarded == null || maximum == null || maximum.signum() <= 0
                || configMaximum == null || configMaximum.signum() <= 0) {
            throw new ConflictException("The CBT result cannot be scaled to the assessment component.");
        }
        return awarded.divide(maximum, 10, RoundingMode.HALF_UP)
                .multiply(configMaximum)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private String transferKey(UUID attemptId, UUID resultId) {
        try {
            String value = attemptId + ":" + resultId;
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256")
                            .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
