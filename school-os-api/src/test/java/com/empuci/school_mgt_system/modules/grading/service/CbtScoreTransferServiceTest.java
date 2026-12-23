package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.grading.repository.StudentScoreRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCbtScoreReconciliationRepository;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentAggregationPolicy;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentDeliveryMode;
import com.empuci.school_mgt_system.modules.grading.entity.StudentScore;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;
import java.util.UUID;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CbtScoreTransferServiceTest {

    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentAttemptResultRepository resultRepository;
    @Mock private AssessmentSessionClassRepository sessionClassRepository;
    @Mock private AssessmentCbtScoreTransferRepository transferRepository;
    @Mock private StudentScoreRepository scoreRepository;
    @Mock private AssessmentConfigRepository assessmentConfigRepository;
    @Mock private ScheduleAccessService access;
    @Mock private AssessmentCbtScoreReconciliationRepository reconciliationRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private AuditService auditService;

    private CbtScoreTransferService service;

    @BeforeEach
    void setUp() {
        service = new CbtScoreTransferService(
                attemptRepository, resultRepository, sessionClassRepository,
                transferRepository, scoreRepository, assessmentConfigRepository, access,
                reconciliationRepository, authorizationService, auditService);
    }

    @Test
    void rejectsOfficialTransferFromPracticeAttempt() {
        UUID attemptId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = new Branch();
        branch.setId(branchId);
        branch.setOrganization(organization);
        User actor = new User();
        actor.setId(UUID.randomUUID());
        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        attempt.setIsPractice(true);
        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(access.currentActor()).thenReturn(actor);
        when(attemptRepository.findForUpdate(
                attemptId, organizationId, branchId)).thenReturn(Optional.of(attempt));

        assertThatThrownBy(() -> service.transfer(attemptId))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Practice attempts");
    }

    @Test
    void concurrentFirstTransferConstraintConflictIsControlled() {
        UUID attemptId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        User actor = User.builder().id(UUID.randomUUID()).build();
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = new Branch();
        branch.setId(branchId);

        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        attempt.setIsPractice(false);
        AssessmentAttemptResult result = new AssessmentAttemptResult();
        result.setId(UUID.randomUUID());
        result.setStatus(AssessmentAttemptResultStatus.APPROVED);
        result.setTotalAwarded(new BigDecimal("8.00"));
        result.setTotalMaximum(new BigDecimal("10.00"));

        var section = com.empuci.school_mgt_system.modules.academic.entity.ClassSection.builder()
                .id(UUID.randomUUID()).build();
        var classes = com.empuci.school_mgt_system.modules.academic.entity.Classes.builder()
                .id(UUID.randomUUID()).build();
        section.setClasses(classes);
        StudentProfile student = StudentProfile.builder().id(UUID.randomUUID())
                .currentClassSection(section).build();
        AssessmentCandidate candidate = AssessmentCandidate.builder().studentProfile(student).build();
        AssessmentSession session = new AssessmentSession();
        session.setId(UUID.randomUUID());
        session.setSubject(new com.empuci.school_mgt_system.modules.academic.entity.Subject());
        session.getSubject().setId(UUID.randomUUID());
        Assessment assessment = com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment.builder()
                .id(UUID.randomUUID()).academicSession(
                        com.empuci.school_mgt_system.modules.academic.entity.AcademicSession.builder()
                                .id(UUID.randomUUID()).build())
                .term(com.empuci.school_mgt_system.modules.academic.entity.Term.builder()
                        .id(UUID.randomUUID()).build())
                .organization(organization).branch(branch).build();
        AssessmentVersion version = AssessmentVersion.builder().assessment(assessment).build();
        session.setVersion(version);
        attempt.setSession(session);
        attempt.setCandidate(candidate);

        AssessmentConfig config = AssessmentConfig.builder()
                .id(UUID.randomUUID()).organization(organization).branch(branch)
                .academicSession(assessment.getAcademicSession()).term(assessment.getTerm())
                .subject(session.getSubject()).classes(classes)
                .isLocked(true).maxScore(new BigDecimal("10.00")).build();
        AssessmentSessionClass mapping = AssessmentSessionClass.builder()
                .classSection(section).assessmentConfig(config)
                .deliveryModeSnapshot(AssessmentDeliveryMode.CBT)
                .aggregationPolicySnapshot(AssessmentAggregationPolicy.SINGLE)
                .build();

        StudentScore score = StudentScore.builder()
                .studentProfile(student).assessmentConfig(config).classSection(section)
                .scoreEarned(new BigDecimal("8.00")).submitted(false).build();

        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(access.currentActor()).thenReturn(actor);
        when(attemptRepository.findForUpdate(attemptId, organizationId, branchId))
                .thenReturn(Optional.of(attempt));
        when(resultRepository.findByAttemptId(attemptId)).thenReturn(Optional.of(result));
        when(transferRepository.findByTransferKey(anyString())).thenReturn(Optional.empty());
        when(sessionClassRepository.findBySessionId(session.getId()))
                .thenReturn(List.of(mapping));
        when(assessmentConfigRepository.findById(config.getId())).thenReturn(Optional.of(config));
        when(scoreRepository.findForTransferUpdate(student.getId(), config.getId()))
                .thenReturn(Optional.empty());
        when(scoreRepository.saveAndFlush(any(StudentScore.class))).thenThrow(
                new DataIntegrityViolationException(
                        "duplicate first transfer",
                        new ConstraintViolationException(
                                "duplicate",
                                new SQLException("duplicate"),
                                "uq_student_assessment")));

        assertThatThrownBy(() -> service.transfer(attemptId))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("concurrent CBT transfer");
    }

    @Test
    void unrelatedDatabaseConstraintFailureIsNotMisclassifiedAsFirstTransferConflict() {
        UUID attemptId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        User actor = User.builder().id(UUID.randomUUID()).build();
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = new Branch();
        branch.setId(branchId);

        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        attempt.setIsPractice(false);
        AssessmentAttemptResult result = new AssessmentAttemptResult();
        result.setId(UUID.randomUUID());
        result.setStatus(AssessmentAttemptResultStatus.APPROVED);
        result.setTotalAwarded(new BigDecimal("8.00"));
        result.setTotalMaximum(new BigDecimal("10.00"));

        var section = com.empuci.school_mgt_system.modules.academic.entity.ClassSection.builder()
                .id(UUID.randomUUID()).build();
        var classes = com.empuci.school_mgt_system.modules.academic.entity.Classes.builder()
                .id(UUID.randomUUID()).build();
        section.setClasses(classes);
        StudentProfile student = StudentProfile.builder().id(UUID.randomUUID())
                .currentClassSection(section).build();
        AssessmentCandidate candidate = AssessmentCandidate.builder().studentProfile(student).build();
        AssessmentSession session = new AssessmentSession();
        session.setId(UUID.randomUUID());
        session.setSubject(new com.empuci.school_mgt_system.modules.academic.entity.Subject());
        session.getSubject().setId(UUID.randomUUID());
        Assessment assessment = com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment.builder()
                .id(UUID.randomUUID()).academicSession(
                        com.empuci.school_mgt_system.modules.academic.entity.AcademicSession.builder()
                                .id(UUID.randomUUID()).build())
                .term(com.empuci.school_mgt_system.modules.academic.entity.Term.builder()
                        .id(UUID.randomUUID()).build())
                .organization(organization).branch(branch).build();
        AssessmentVersion version = AssessmentVersion.builder().assessment(assessment).build();
        session.setVersion(version);
        attempt.setSession(session);
        attempt.setCandidate(candidate);

        AssessmentConfig config = AssessmentConfig.builder()
                .id(UUID.randomUUID()).organization(organization).branch(branch)
                .academicSession(assessment.getAcademicSession()).term(assessment.getTerm())
                .subject(session.getSubject()).classes(classes)
                .isLocked(true).maxScore(new BigDecimal("10.00")).build();
        AssessmentSessionClass mapping = AssessmentSessionClass.builder()
                .classSection(section).assessmentConfig(config)
                .deliveryModeSnapshot(AssessmentDeliveryMode.CBT)
                .aggregationPolicySnapshot(AssessmentAggregationPolicy.SINGLE)
                .build();

        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(access.currentActor()).thenReturn(actor);
        when(attemptRepository.findForUpdate(attemptId, organizationId, branchId))
                .thenReturn(Optional.of(attempt));
        when(resultRepository.findByAttemptId(attemptId)).thenReturn(Optional.of(result));
        when(transferRepository.findByTransferKey(anyString())).thenReturn(Optional.empty());
        when(sessionClassRepository.findBySessionId(session.getId()))
                .thenReturn(List.of(mapping));
        when(assessmentConfigRepository.findById(config.getId())).thenReturn(Optional.of(config));
        when(scoreRepository.findForTransferUpdate(student.getId(), config.getId()))
                .thenReturn(Optional.empty());
        when(scoreRepository.saveAndFlush(any(StudentScore.class))).thenThrow(
                new DataIntegrityViolationException(
                        "unrelated constraint",
                        new ConstraintViolationException(
                                "unrelated",
                                new SQLException("unrelated"),
                                "some_other_constraint")));

        assertThatThrownBy(() -> service.transfer(attemptId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsUnapprovedAttemptResultTransfer() {
        UUID attemptId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = new Branch();
        branch.setId(branchId);
        branch.setOrganization(organization);
        User actor = new User();
        actor.setId(UUID.randomUUID());
        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        attempt.setIsPractice(false);
        AssessmentAttemptResult result = new AssessmentAttemptResult();
        result.setStatus(AssessmentAttemptResultStatus.DRAFT);
        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(access.currentActor()).thenReturn(actor);
        when(attemptRepository.findForUpdate(
                attemptId, organizationId, branchId)).thenReturn(Optional.of(attempt));
        when(resultRepository.findByAttemptId(attemptId)).thenReturn(Optional.of(result));

        assertThatThrownBy(() -> service.transfer(attemptId))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("approved");
    }

    @Test
    void correctedResultRequiresAndPerformsAuthorizedDraftScoreReconciliation() {
        UUID attemptId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID configId = UUID.randomUUID();
        UUID scoreId = UUID.randomUUID();
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = new Branch();
        branch.setId(branchId);
        branch.setOrganization(organization);
        User actor = new User();
        actor.setId(UUID.randomUUID());

        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        attempt.setIsPractice(false);
        AssessmentAttemptResult result = new AssessmentAttemptResult();
        result.setId(UUID.randomUUID());
        result.setStatus(AssessmentAttemptResultStatus.CORRECTED);
        result.setTotalAwarded(new BigDecimal("7.00"));
        result.setTotalMaximum(new BigDecimal("10.00"));

        AssessmentCbtScoreTransfer existingTransfer = new AssessmentCbtScoreTransfer();
        existingTransfer.setId(UUID.randomUUID());
        existingTransfer.setStudentScoreId(scoreId);
        existingTransfer.setAssessmentConfigId(configId);
        existingTransfer.setAttemptId(attemptId);
        existingTransfer.setResultId(result.getId());
        existingTransfer.setTransferredMarks(new BigDecimal("7.00"));
        existingTransfer.setTransferredMaximum(new BigDecimal("10.00"));

        StudentProfile student = StudentProfile.builder().id(UUID.randomUUID()).build();
        com.empuci.school_mgt_system.modules.academic.entity.ClassSection section =
                com.empuci.school_mgt_system.modules.academic.entity.ClassSection.builder()
                        .id(UUID.randomUUID()).build();
        AssessmentConfig config = AssessmentConfig.builder()
                .id(configId).organization(organization).branch(branch)
                .isLocked(true).maxScore(new BigDecimal("10.00")).build();
        StudentScore score = StudentScore.builder()
                .studentProfile(student).assessmentConfig(config).classSection(section)
                .scoreEarned(new BigDecimal("5.00")).recordedBy(actor.getId())
                .submitted(false).build();
        score.setId(scoreId);

        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(access.currentActor()).thenReturn(actor);
        when(authorizationService.hasOrganizationPermission(
                actor.getId(), organizationId, branchId, "ASSESSMENT_CBT_RECONCILE"))
                .thenReturn(true);
        when(attemptRepository.findForUpdate(attemptId, organizationId, branchId))
                .thenReturn(Optional.of(attempt));
        when(resultRepository.findByAttemptId(attemptId)).thenReturn(Optional.of(result));
        when(transferRepository.findByAttemptId(attemptId))
                .thenReturn(Optional.of(existingTransfer));
        when(scoreRepository.findById(scoreId)).thenReturn(Optional.of(score));
        when(scoreRepository.findForTransferUpdate(student.getId(), configId))
                .thenReturn(Optional.of(score));
        when(scoreRepository.save(score)).thenReturn(score);

        var reconciled = service.reconcile(attemptId, "Corrected after moderator review.");

        assertThat(reconciled.getScoreEarned()).isEqualByComparingTo("7.00");
        assertThat(reconciled.getSubmitted()).isFalse();
        verify(reconciliationRepository).save(any(AssessmentCbtScoreReconciliation.class));
        verify(transferRepository).save(existingTransfer);
        verify(auditService).record(any(), eq(branchId), eq("ASSESSMENT_CBT_SCORE_RECONCILED"),
                eq("ASSESSMENT_CBT_SCORE_TRANSFER"), eq(existingTransfer.getId()), any());
    }

    @Test
    void repeatedApprovedTransferReturnsTheExistingStudentScore() {
        UUID attemptId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID resultId = UUID.randomUUID();
        UUID scoreId = UUID.randomUUID();

        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        attempt.setIsPractice(false);
        AssessmentAttemptResult result = new AssessmentAttemptResult();
        result.setId(resultId);
        result.setStatus(AssessmentAttemptResultStatus.APPROVED);
        AssessmentCbtScoreTransfer transfer = new AssessmentCbtScoreTransfer();
        transfer.setStudentScoreId(scoreId);

        StudentProfile student = StudentProfile.builder().id(UUID.randomUUID()).build();
        StudentScore score = StudentScore.builder()
                .studentProfile(student).scoreEarned(new BigDecimal("8.00"))
                .submitted(false).build();
        score.setId(scoreId);

        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(access.currentActor()).thenReturn(User.builder().id(UUID.randomUUID()).build());
        when(attemptRepository.findForUpdate(attemptId, organizationId, branchId))
                .thenReturn(Optional.of(attempt));
        when(resultRepository.findByAttemptId(attemptId)).thenReturn(Optional.of(result));
        when(transferRepository.findByTransferKey(anyString()))
                .thenReturn(Optional.of(transfer));
        when(scoreRepository.findById(scoreId)).thenReturn(Optional.of(score));

        var returned = service.transfer(attemptId);

        assertThat(returned.getId()).isEqualTo(scoreId);
        verify(transferRepository, org.mockito.Mockito.never()).save(any());
        verify(scoreRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void correctedResultWithoutExistingTransferCannotBeReconciled() {
        UUID attemptId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        User actor = User.builder().id(UUID.randomUUID()).build();
        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        AssessmentAttemptResult result = new AssessmentAttemptResult();
        result.setId(UUID.randomUUID());
        result.setStatus(AssessmentAttemptResultStatus.CORRECTED);

        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(access.currentActor()).thenReturn(actor);
        when(authorizationService.hasOrganizationPermission(
                actor.getId(), organizationId, branchId, "ASSESSMENT_CBT_RECONCILE"))
                .thenReturn(true);
        when(attemptRepository.findForUpdate(attemptId, organizationId, branchId))
                .thenReturn(Optional.of(attempt));
        when(resultRepository.findByAttemptId(attemptId)).thenReturn(Optional.of(result));
        when(transferRepository.findByAttemptId(attemptId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.reconcile(attemptId, "Corrected result reconciliation"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("No existing gradebook transfer");
    }
}
