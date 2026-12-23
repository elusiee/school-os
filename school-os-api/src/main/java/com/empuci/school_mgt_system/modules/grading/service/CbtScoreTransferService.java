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
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCbtScoreReconciliationRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.grading.dto.CbtTransferStatusResponse;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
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
    private final AssessmentCbtScoreReconciliationRepository reconciliationRepository;
    private final AuthorizationService authorizationService;
    private final AuditService auditService;

    @Transactional
    public StudentScore transfer(UUID attemptId) {
        User actor = access.currentActor();
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();

        AssessmentAttempt attempt = attemptRepository
                .findForUpdate(attemptId, organizationId, branchId)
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
            if (result.getStatus() == AssessmentAttemptResultStatus.CORRECTED) {
                throw new ConflictException(
                        "The CBT result was corrected and requires authorized reconciliation.");
            }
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
                .filter(value -> session.getVersion() != null
                        && session.getVersion().getAssessment() != null
                        && value.getAcademicSession() != null
                        && session.getVersion().getAssessment().getAcademicSession() != null
                        && value.getAcademicSession().getId().equals(
                        session.getVersion().getAssessment().getAcademicSession().getId()))
                .filter(value -> value.getTerm() != null
                        && session.getVersion().getAssessment().getTerm() != null
                        && value.getTerm().getId().equals(
                        session.getVersion().getAssessment().getTerm().getId()))
                .filter(value -> value.getSubject() != null
                        && session.getSubject() != null
                        && value.getSubject().getId().equals(session.getSubject().getId()))
                .filter(value -> value.getClasses() != null
                        && student.getCurrentClassSection() != null
                        && student.getCurrentClassSection().getClasses() != null
                        && value.getClasses().getId().equals(
                        student.getCurrentClassSection().getClasses().getId()))
                .orElseThrow(() -> new ConflictException(
                        "The CBT result does not map to a locked assessment component."));

        var existingScore = scoreRepository.findForTransferUpdate(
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
        try {
            score = scoreRepository.saveAndFlush(score);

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
            transferRepository.saveAndFlush(transfer);
        } catch (DataIntegrityViolationException exception) {
            if (isKnownFirstTransferConstraint(exception)) {
                throw new ConflictException(
                        "A concurrent CBT transfer already created or is creating this gradebook record.");
            }
            throw exception;
        }
        return score;
    }

    @Transactional(readOnly = true)
    public CbtTransferStatusResponse status(UUID attemptId) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        AssessmentAttempt attempt = attemptRepository
                .findByIdAndOrganizationIdAndBranchId(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("CBT attempt not found."));
        AssessmentAttemptResult result = resultRepository.findByAttemptId(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("CBT result not found."));
        var existingTransfer = transferRepository.findByAttemptId(attemptId);
        if (existingTransfer.isPresent()) {
            StudentScore score = scoreRepository.findById(existingTransfer.get().getStudentScoreId())
                    .orElseThrow(() -> new ResourceNotFoundException("Transferred score not found."));
            AssessmentConfig config = score.getAssessmentConfig();
            if (result.getStatus() == AssessmentAttemptResultStatus.CORRECTED) {
                return new CbtTransferStatusResponse(
                        attemptId, result.getId(), "RECONCILIATION_REQUIRED",
                        score.getId(), config.getId(), config.getName(),
                        score.getScoreEarned(), config.getMaxScore(),
                        Boolean.TRUE.equals(score.getSubmitted()),
                        existingTransfer.get().getTransferredAt());
            }
            return new CbtTransferStatusResponse(
                    attemptId, result.getId(), "TRANSFERRED",
                    score.getId(), config.getId(), config.getName(),
                    score.getScoreEarned(), config.getMaxScore(),
                    Boolean.TRUE.equals(score.getSubmitted()),
                    existingTransfer.get().getTransferredAt());
        }
        if (result.getStatus() != AssessmentAttemptResultStatus.APPROVED
                && result.getStatus() != AssessmentAttemptResultStatus.PUBLISHED) {
            return new CbtTransferStatusResponse(
                    attemptId, result.getId(), "NOT_ELIGIBLE",
                    null, null, null, null, null, null, null);
        }
        return new CbtTransferStatusResponse(
                attemptId, result.getId(), "ELIGIBLE",
                null, null, null, result.getTotalAwarded(), result.getTotalMaximum(),
                false, null);
    }

    @Transactional
    public StudentScore reconcile(UUID attemptId, String reason) {
        User actor = access.currentActor();
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        if (reason == null || reason.isBlank() || reason.trim().length() > 2000) {
            throw new ConflictException("A reconciliation reason between 1 and 2000 characters is required.");
        }
        if (!authorizationService.hasOrganizationPermission(
                actor.getId(), organizationId, branchId, "ASSESSMENT_CBT_RECONCILE")) {
            throw new ConflictException("Permission required: ASSESSMENT_CBT_RECONCILE");
        }
        AssessmentAttempt attempt = attemptRepository
                .findForUpdate(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("CBT attempt not found."));
        AssessmentAttemptResult result = resultRepository.findByAttemptId(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("CBT result not found."));
        if (result.getStatus() != AssessmentAttemptResultStatus.CORRECTED) {
            throw new ConflictException("Only a corrected CBT result can be reconciled.");
        }
        AssessmentCbtScoreTransfer existingTransfer = transferRepository.findByAttemptId(attemptId)
                .orElseThrow(() -> new ConflictException(
                        "No existing gradebook transfer exists to reconcile."));
        StudentScore existingScore = scoreRepository.findById(existingTransfer.getStudentScoreId())
                .orElseThrow(() -> new ResourceNotFoundException("Transferred student score not found."));
        StudentScore score = scoreRepository.findForTransferUpdate(
                        existingScore.getStudentProfile().getId(),
                        existingTransfer.getAssessmentConfigId())
                .orElseThrow(() -> new ResourceNotFoundException("Transferred student score not found."));
        if (Boolean.TRUE.equals(score.getSubmitted())) {
            throw new ConflictException("A submitted or locked gradebook score cannot be reconciled.");
        }
        AssessmentConfig config = score.getAssessmentConfig();
        if (!Boolean.TRUE.equals(config.getIsLocked())) {
            throw new ConflictException("The destination assessment component is not locked.");
        }
        BigDecimal reconciled = scaleToConfig(
                result.getTotalAwarded(), result.getTotalMaximum(), config.getMaxScore());
        BigDecimal previous = score.getScoreEarned();
        score.setScoreEarned(reconciled);
        score.setUpdatedAt(Instant.now());
        score = scoreRepository.save(score);

        AssessmentCbtScoreReconciliation reconciliation = new AssessmentCbtScoreReconciliation();
        reconciliation.setOrganizationId(organizationId);
        reconciliation.setBranchId(branchId);
        reconciliation.setAttemptId(attemptId);
        reconciliation.setResultId(result.getId());
        reconciliation.setStudentScoreId(score.getId());
        reconciliation.setAssessmentConfigId(config.getId());
        reconciliation.setClassSectionId(score.getClassSection().getId());
        reconciliation.setPreviousScore(previous);
        reconciliation.setReconciledScore(reconciled);
        reconciliation.setMaximumScore(config.getMaxScore());
        reconciliation.setReason(reason.trim());
        reconciliation.setReconciledBy(actor.getId());
        reconciliationRepository.save(reconciliation);

        existingTransfer.setTransferredMarks(reconciled);
        existingTransfer.setTransferredMaximum(config.getMaxScore());
        transferRepository.save(existingTransfer);
        auditService.record(actor, branchId, "ASSESSMENT_CBT_SCORE_RECONCILED",
                "ASSESSMENT_CBT_SCORE_TRANSFER", existingTransfer.getId(),
                "attemptId=" + attemptId + "; previous=" + previous
                        + "; reconciled=" + reconciled + "; reason=" + reason.trim());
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

    private boolean isKnownFirstTransferConstraint(DataIntegrityViolationException exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof ConstraintViolationException constraint) {
                String name = constraint.getConstraintName();
                if ("uq_student_assessment".equals(name)
                        || "uq_student_scores_cbt_transfer_key".equals(name)
                        || "uq_assessment_cbt_score_attempt".equals(name)
                        || "uq_assessment_cbt_score_transfer_result".equals(name)
                        || "assessment_cbt_score_transfers_result_id_key".equals(name)
                        || "assessment_cbt_score_transfers_student_score_id_key".equals(name)
                        || "assessment_cbt_score_transfers_transfer_key_key".equals(name)) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }
}
