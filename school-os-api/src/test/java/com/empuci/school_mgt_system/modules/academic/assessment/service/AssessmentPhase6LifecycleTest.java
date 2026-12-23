package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.academic.assessment.controller.AssessmentResultController;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.prepost.PreAuthorize;
import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentPhase6LifecycleTest {

    private static final UUID ORG = UUID.randomUUID();
    private static final UUID BRANCH = UUID.randomUUID();
    private static final UUID ATTEMPT_ID = UUID.randomUUID();
    private static final UUID RESULT_ID = UUID.randomUUID();

    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentAttemptAnswerRepository answerRepository;
    @Mock private AssessmentAttemptEventRepository eventRepository;
    @Mock private AssessmentIncidentRepository incidentRepository;
    @Mock private AssessmentAttemptResultRepository resultRepository;
    @Mock private AssessmentAttemptResultMarkRepository markRepository;
    @Mock private AssessmentAttemptResultMarkHistoryRepository markHistoryRepository;
    @Mock private AssessmentAttemptResultCorrectionRepository correctionRepository;
    @Mock private AssessmentCandidatePaperRepository candidatePaperRepository;
    @Mock private AssessmentCandidateRepository candidateRepository;
    @Mock private AssessmentDeviceLeaseRepository deviceLeaseRepository;
    @Mock private AssessmentDeviceService deviceService;
    @Mock private AssessmentObjectiveMarkingService objectiveMarker;
    @Mock private AssessmentAccessService assessmentAccess;
    @Mock private ScheduleAccessService access;
    @Mock private AuditService audit;

    private AssessmentAttemptService service;
    private AssessmentAttempt attempt;
    private AssessmentAttemptResult result;

    @BeforeEach
    void setUp() {
        TenantContext.setOrganizationId(ORG);
        service = new AssessmentAttemptService(
                attemptRepository, answerRepository, eventRepository, incidentRepository,
                resultRepository, markRepository, markHistoryRepository, correctionRepository,
                candidatePaperRepository, candidateRepository, deviceLeaseRepository, deviceService,
                objectiveMarker, assessmentAccess, access, audit, new ObjectMapper());
        AssessmentSession session = mock(AssessmentSession.class);
        AssessmentCandidate candidate = mock(AssessmentCandidate.class);
        attempt = new AssessmentAttempt();
        attempt.setId(ATTEMPT_ID);
        attempt.setOrganizationId(ORG);
        attempt.setBranchId(BRANCH);
        attempt.setSession(session);
        attempt.setCandidate(candidate);
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        result = new AssessmentAttemptResult();
        result.setId(RESULT_ID);
        result.setAttemptId(ATTEMPT_ID);
        result.setOrganizationId(ORG);
        result.setBranchId(BRANCH);
        result.setStatus(AssessmentAttemptResultStatus.DRAFT);
        result.setTotalAwarded(new BigDecimal("6.00"));
        result.setTotalMaximum(new BigDecimal("10.00"));
        when(access.organizationId()).thenReturn(ORG);
        when(access.branchId()).thenReturn(BRANCH);
        when(access.currentActor()).thenReturn(User.builder().id(UUID.randomUUID()).isActive(true).build());
        when(attemptRepository.findForUpdate(ATTEMPT_ID, ORG, BRANCH))
                .thenReturn(Optional.of(attempt));
        when(attemptRepository.findById(ATTEMPT_ID)).thenReturn(Optional.of(attempt));
        when(resultRepository.findByAttemptId(ATTEMPT_ID)).thenReturn(Optional.of(result));
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    @Test
    void submitForModerationMovesACompletedResultToPendingModeration() {
        var response = service.submitForModeration(ATTEMPT_ID);

        assertThat(response.status()).isEqualTo(AssessmentAttemptResultStatus.PENDING_MODERATION);
        assertThat(result.getStatus()).isEqualTo(AssessmentAttemptResultStatus.PENDING_MODERATION);
        verify(resultRepository).save(result);
        verify(audit).record(any(), eq(BRANCH), eq("ASSESSMENT_ATTEMPT_MARKING_SUBMITTED"),
                eq("ASSESSMENT_ATTEMPT_RESULT"), eq(RESULT_ID), any());
    }

    @Test
    void moderationReturnMovesAResultBackToDraftWithAudit() {
        result.setStatus(AssessmentAttemptResultStatus.PENDING_MODERATION);

        var response = service.returnForCorrection(ATTEMPT_ID, "Manual evidence needs clarification.");

        assertThat(response.status()).isEqualTo(AssessmentAttemptResultStatus.DRAFT);
        verify(audit).record(any(), eq(BRANCH), eq("ASSESSMENT_ATTEMPT_MARKING_RETURNED"),
                eq("ASSESSMENT_ATTEMPT_RESULT"), eq(RESULT_ID), any());
    }

    @Test
    void correctionCreatesImmutableHistoryAndChangesOnlyTheResultVersion() {
        result.setStatus(AssessmentAttemptResultStatus.PUBLISHED);

        var response = service.correctResult(
                ATTEMPT_ID, "Recalculated after moderation.", new BigDecimal("7.00"));

        assertThat(response.status()).isEqualTo(AssessmentAttemptResultStatus.CORRECTED);
        assertThat(result.getCorrectionReason()).isEqualTo("Recalculated after moderation.");
        assertThat(result.getTotalAwarded()).isEqualByComparingTo("7.00");
        verify(correctionRepository).save(any(AssessmentAttemptResultCorrection.class));
        verify(audit).record(any(), eq(BRANCH), eq("ASSESSMENT_ATTEMPT_RESULT_CORRECTED"),
                eq("ASSESSMENT_ATTEMPT_RESULT"), eq(RESULT_ID), any());
    }

    @Test
    void correctionRejectsInvalidTotalsAndUnapprovedStates() {
        result.setStatus(AssessmentAttemptResultStatus.DRAFT);
        assertThatThrownBy(() -> service.correctResult(
                ATTEMPT_ID, "Invalid correction", new BigDecimal("7.00")))
                .isInstanceOf(ConflictException.class);

        result.setStatus(AssessmentAttemptResultStatus.PUBLISHED);
        assertThatThrownBy(() -> service.correctResult(
                ATTEMPT_ID, "Invalid total", new BigDecimal("11.00")))
                .isInstanceOf(IllegalArgumentException.class);
        verify(correctionRepository, never()).save(any());
    }

    @Test
    void resultEndpointsUseSeparateMarkModerationApprovePublishAndCorrectionPermissions() throws Exception {
        assertPermission("mark", "ASSESSMENT_MARK_SUBMIT");
        assertPermission("submitModeration", "ASSESSMENT_MARK_SUBMIT");
        assertPermission("returnModeration", "ASSESSMENT_MODERATE_RESULTS");
        assertPermission("approve", "ASSESSMENT_APPROVE_RESULTS");
        assertPermission("publish", "ASSESSMENT_PUBLISH_RESULTS");
        assertPermission("correct", "ASSESSMENT_CORRECT_RESULTS");
    }

    private void assertPermission(String methodName, String permission) throws Exception {
        Method method = java.util.Arrays.stream(AssessmentResultController.class.getMethods())
                .filter(value -> value.getName().equals(methodName))
                .findFirst()
                .orElseThrow();
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
        assertThat(preAuthorize).isNotNull();
        assertThat(preAuthorize.value()).contains(permission);
    }
}
