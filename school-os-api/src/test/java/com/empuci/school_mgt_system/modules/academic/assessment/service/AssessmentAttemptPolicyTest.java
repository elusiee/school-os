package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.assessment.controller.AssessmentResultController;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import jakarta.persistence.LockModeType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.data.jpa.repository.Lock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.lang.reflect.Method;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentAttemptPolicyTest {

    private static final UUID ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID BRANCH_ID = UUID.randomUUID();
    private static final UUID SESSION_ID = UUID.randomUUID();
    private static final UUID VERSION_ID = UUID.randomUUID();
    private static final UUID CANDIDATE_ID = UUID.randomUUID();
    private static final UUID LEASE_ID = UUID.randomUUID();
    private static final UUID PAPER_ID = UUID.randomUUID();
    private static final UUID ATTEMPT_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final String CANDIDATE_TOKEN = "candidate-token";
    private static final String DEVICE_TOKEN = "device-token";

    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentAttemptAnswerRepository answerRepository;
    @Mock private AssessmentAttemptEventRepository eventRepository;
    @Mock private AssessmentIncidentRepository incidentRepository;
    @Mock private AssessmentAttemptResultRepository resultRepository;
    @Mock private AssessmentAttemptResultMarkRepository markRepository;
    @Mock private AssessmentCandidatePaperRepository candidatePaperRepository;
    @Mock private AssessmentCandidateRepository candidateRepository;
    @Mock private AssessmentDeviceLeaseRepository deviceLeaseRepository;
    @Mock private AssessmentDeviceService deviceService;
    @Mock private AssessmentObjectiveMarkingService objectiveMarker;
    @Mock private AssessmentAccessService assessmentAccess;
    @Mock private ScheduleAccessService access;
    @Mock private AuditService audit;

    private AssessmentAttemptService service;

    @BeforeEach
    void setUp() {
        service = new AssessmentAttemptService(
                attemptRepository, answerRepository, eventRepository, incidentRepository,
                resultRepository, markRepository, null, null,
                candidatePaperRepository, candidateRepository, deviceLeaseRepository, deviceService,
                objectiveMarker, assessmentAccess, access, audit, new ObjectMapper());
    }

    @Test
    void rejectsStartWhenSessionIsCancelled() {
        AssessmentSession session = mock(AssessmentSession.class);
        AssessmentDeviceLease lease = mock(AssessmentDeviceLease.class);
        AssessmentCandidate candidate = mock(AssessmentCandidate.class);
        AssessmentVersion version = mock(AssessmentVersion.class);
        com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment assessment =
                mock(com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment.class);
        Organization organization = mock(Organization.class);
        Branch branch = mock(Branch.class);

        when(deviceService.requireCandidateAccessForAttempt(CANDIDATE_TOKEN, DEVICE_TOKEN, SESSION_ID))
                .thenReturn(lease);
        when(lease.getPracticeMode()).thenReturn(false);
        when(lease.getStatus()).thenReturn(AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED);
        when(lease.getSession()).thenReturn(session);
        when(lease.getCandidate()).thenReturn(candidate);
        when(lease.getOrganizationId()).thenReturn(ORGANIZATION_ID);
        when(lease.getBranchId()).thenReturn(BRANCH_ID);
        when(session.getStatus()).thenReturn(AssessmentSessionStatus.CANCELLED);
        when(session.getVersion()).thenReturn(version);
        when(version.getStatus()).thenReturn(AssessmentVersionStatus.PUBLISHED);
        when(version.getAssessment()).thenReturn(assessment);
        when(assessment.getOrganization()).thenReturn(organization);
        when(assessment.getBranch()).thenReturn(branch);
        when(assessment.getIsActive()).thenReturn(true);
        when(organization.getId()).thenReturn(ORGANIZATION_ID);
        when(branch.getId()).thenReturn(BRANCH_ID);
        when(candidate.getIncluded()).thenReturn(true);

        assertThatThrownBy(() -> service.start(SESSION_ID, CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("no longer published");
    }

    @Test
    void permitsTheFirstAttemptWhenNoPolicyWasIncludedInTheLegacySnapshot() {
        givenStart(0, "{\"durationMinutes\":60,\"sections\":[]}");

        var response = service.start(SESSION_ID, CANDIDATE_TOKEN, DEVICE_TOKEN);

        assertThat(response.attemptNumber()).isEqualTo(1);
        verify(deviceService).confirmAttemptStarted(eq(CANDIDATE_ID), eq(SESSION_ID), any());
    }

    @Test
    void practiceStartIsSeparatedFromOfficialAttemptLimits() {
        givenStart(12, "{\"durationMinutes\":60,\"maxAttempts\":1,\"sections\":[]}", true);

        var response = service.startPractice(SESSION_ID, CANDIDATE_TOKEN, DEVICE_TOKEN);

        assertThat(response.isPractice()).isTrue();
        assertThat(response.attemptNumber()).isEqualTo(1);
        verify(attemptRepository).countBySessionIdAndCandidateIdAndIsPracticeFalse(
                SESSION_ID, CANDIDATE_ID);
    }

    @Test
    void doesNotStartPracticeWhenTheRedeemedLeaseWasBoundToOfficialMode() {
        givenStart(0, "{\"durationMinutes\":60,\"sections\":[]}");

        assertThatThrownBy(() -> service.startPractice(SESSION_ID, CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("does not match this assignment");
        verify(attemptRepository, never()).save(any(AssessmentAttempt.class));
    }

    @Test
    void doesNotCreateAnotherAttemptForACompletedAttemptOnTheRedeemedLease() {
        givenStart(0, "{\"durationMinutes\":60,\"sections\":[]}");
        AssessmentAttempt completed = new AssessmentAttempt();
        completed.setDeviceLeaseId(LEASE_ID);
        completed.setStatus(AssessmentAttemptStatus.SUBMITTED);
        when(attemptRepository.findBySessionIdAndCandidateIdOrderByAttemptNumberDesc(
                SESSION_ID, CANDIDATE_ID)).thenReturn(java.util.List.of(completed));

        assertThatThrownBy(() -> service.start(SESSION_ID, CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already has an attempt");
        verify(attemptRepository, never()).save(any(AssessmentAttempt.class));
        verify(deviceService, never()).confirmAttemptStarted(any(), any(), any());
    }

    @Test
    void startRetriesAndResumeReuseTheSameLeaseBoundAttemptAndDeadline() {
        givenStart(0, "{\"durationMinutes\":60,\"maxAttempts\":1,\"sections\":[]}");
        AssessmentSession session = session();
        AssessmentCandidate candidate = candidate();
        AssessmentDeviceLease lease = mock(AssessmentDeviceLease.class);
        when(deviceService.requireCandidateAccessForAttempt(CANDIDATE_TOKEN, DEVICE_TOKEN, SESSION_ID))
                .thenReturn(lease);
        when(deviceService.requireCandidateAccess(CANDIDATE_TOKEN, DEVICE_TOKEN))
                .thenReturn(lease);
        when(lease.getPracticeMode()).thenReturn(false);
        when(lease.getStatus()).thenReturn(AssessmentDeviceLeaseStatus.IN_USE);
        when(lease.getId()).thenReturn(LEASE_ID);
        when(lease.getOrganizationId()).thenReturn(ORGANIZATION_ID);
        when(lease.getBranchId()).thenReturn(BRANCH_ID);
        when(lease.getSession()).thenReturn(session);
        when(lease.getCandidate()).thenReturn(candidate);
        when(lease.getPracticeMode()).thenReturn(false);
        when(lease.getStatus()).thenReturn(AssessmentDeviceLeaseStatus.IN_USE);
        when(candidateRepository.findForAttemptPolicy(
                SESSION_ID, CANDIDATE_ID, ORGANIZATION_ID, BRANCH_ID)).thenReturn(Optional.of(candidate));

        OffsetDateTime startedAt = OffsetDateTime.now().minusMinutes(10);
        OffsetDateTime deadline = OffsetDateTime.now().plusMinutes(50);
        AssessmentAttempt active = new AssessmentAttempt();
        active.setId(ATTEMPT_ID);
        active.setOrganizationId(ORGANIZATION_ID);
        active.setBranchId(BRANCH_ID);
        active.setSession(session);
        active.setCandidate(candidate);
        active.setCandidatePaperId(PAPER_ID);
        active.setDeviceLeaseId(LEASE_ID);
        active.setAttemptNumber(1);
        active.setStatus(AssessmentAttemptStatus.IN_PROGRESS);
        active.setIsPractice(false);
        active.setCurrentQuestionNumber(2);
        active.setStartedAt(startedAt);
        active.setDeadlineAt(deadline);
        when(attemptRepository.findActiveForUpdate(
                SESSION_ID, CANDIDATE_ID, AssessmentAttemptStatus.IN_PROGRESS))
                .thenReturn(Optional.of(active));
        AssessmentCandidatePaper paper = mock(AssessmentCandidatePaper.class);
        when(paper.getPaperJson()).thenReturn(
                "{\"durationMinutes\":60,\"maxAttempts\":1,\"sections\":[]}");
        when(candidatePaperRepository.findById(PAPER_ID))
                .thenReturn(Optional.of(paper));

        var firstStart = service.start(SESSION_ID, CANDIDATE_TOKEN, DEVICE_TOKEN);
        var retryStart = service.start(SESSION_ID, CANDIDATE_TOKEN, DEVICE_TOKEN);
        var resumed = service.resume(CANDIDATE_TOKEN, DEVICE_TOKEN);

        assertThat(firstStart.attemptId()).isEqualTo(ATTEMPT_ID);
        assertThat(retryStart.attemptId()).isEqualTo(ATTEMPT_ID);
        assertThat(resumed.attempt().attemptId()).isEqualTo(ATTEMPT_ID);
        assertThat(firstStart.deadlineAt()).isEqualTo(deadline);
        assertThat(retryStart.deadlineAt()).isEqualTo(deadline);
        assertThat(resumed.attempt().deadlineAt()).isEqualTo(deadline);
        verify(attemptRepository, never()).save(any(AssessmentAttempt.class));
        verify(deviceService, never()).confirmAttemptStarted(any(), any(), any());
    }

    @Test
    void practiceAttemptsCannotEnterOfficialMarkingWorkflow() {
        when(access.organizationId()).thenReturn(ORGANIZATION_ID);
        when(access.branchId()).thenReturn(BRANCH_ID);
        AssessmentAttempt practice = new AssessmentAttempt();
        practice.setIsPractice(true);
        when(attemptRepository.findForUpdate(ATTEMPT_ID, ORGANIZATION_ID, BRANCH_ID))
                .thenReturn(Optional.of(practice));

        assertThatThrownBy(() -> service.markManually(
                ATTEMPT_ID, 1, java.math.BigDecimal.ONE, "Practice review"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Practice attempts");
        verifyNoInteractions(resultRepository);
    }

    @Test
    void rejectsASecondAttemptWhenTheLegacySnapshotDefaultsToOne() {
        givenStart(1, "{\"durationMinutes\":60,\"sections\":[]}");

        assertThatThrownBy(() -> service.start(SESSION_ID, CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("attempt limit");
        verify(attemptRepository, never()).save(any());
    }

    @Test
    void permitsAnAuthorizedRetakeWithinThePublishedLimit() {
        givenStart(1, "{\"durationMinutes\":60,\"maxAttempts\":2,\"sections\":[]}");

        var response = service.start(SESSION_ID, CANDIDATE_TOKEN, DEVICE_TOKEN);

        assertThat(response.attemptNumber()).isEqualTo(2);
    }

    @Test
    void rejectsAttemptsBeyondThePublishedLimit() {
        givenStart(2, "{\"durationMinutes\":60,\"maxAttempts\":2,\"sections\":[]}");

        assertThatThrownBy(() -> service.start(SESSION_ID, CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("attempt limit");
        verify(attemptRepository, never()).save(any());
    }

    @Test
    void permitsAConfiguredAttemptNumberAboveTenWithoutAnImplementationCeiling() {
        givenStart(10, "{\"durationMinutes\":60,\"maxAttempts\":12,\"sections\":[]}");

        var response = service.start(SESSION_ID, CANDIDATE_TOKEN, DEVICE_TOKEN);

        assertThat(response.attemptNumber()).isEqualTo(11);
    }

    @Test
    void rejectsResetWithoutAReasonBeforeLoadingCandidateOrAttempt() {
        assertThatThrownBy(() -> service.resetAttempt(ATTEMPT_ID, "  "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("reset reason");

        verifyNoInteractions(attemptRepository, candidateRepository, assessmentAccess, audit);
    }

    @Test
    void resetsOnlyWithinThePolicyAndPreservesPreviousAnswersAndResult() {
        var fixture = givenReset(AssessmentAttemptResultStatus.DRAFT, 1, 2);

        service.resetAttempt(ATTEMPT_ID, "Approved candidate retake");

        assertThat(fixture.attempt().getStatus()).isEqualTo(AssessmentAttemptStatus.RESET);
        assertThat(fixture.attempt().getResetBy()).isEqualTo(ACTOR_ID);
        assertThat(fixture.attempt().getResetReason()).isEqualTo("Approved candidate retake");
        assertThat(fixture.attempt().getResetAt()).isNotNull();
        assertThat(fixture.result().getStatus()).isEqualTo(AssessmentAttemptResultStatus.DRAFT);
        verify(attemptRepository).save(fixture.attempt());
        verify(resultRepository, never()).save(any());
        verifyNoInteractions(answerRepository, markRepository);

        ArgumentCaptor<AssessmentAttemptEvent> eventCaptor =
                ArgumentCaptor.forClass(AssessmentAttemptEvent.class);
        verify(eventRepository).save(eventCaptor.capture());
        assertThat(eventCaptor.getValue().getEventType()).isEqualTo("ATTEMPT_RESET");
        assertThat(eventCaptor.getValue().getDetailsJson()).contains("Approved candidate retake", ACTOR_ID.toString());
        verify(audit).record(any(User.class), eq(BRANCH_ID), eq("ASSESSMENT_ATTEMPT_RESET"),
                eq("ASSESSMENT_ATTEMPT"), eq(ATTEMPT_ID), contains("Approved candidate retake"));
    }

    @Test
    void rejectsResetAfterTheConfiguredAttemptAllowanceIsConsumed() {
        givenReset(AssessmentAttemptResultStatus.DRAFT, 2, 2);

        assertThatThrownBy(() -> service.resetAttempt(ATTEMPT_ID, "Approved candidate retake"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("attempt limit");
        verify(attemptRepository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = AssessmentAttemptResultStatus.class, names = {"APPROVED", "PUBLISHED", "CORRECTED"})
    void rejectsResetWhenTheResultIsAlreadyApprovedOrPublished(AssessmentAttemptResultStatus status) {
        givenReset(status, 1, 2);

        assertThatThrownBy(() -> service.resetAttempt(ATTEMPT_ID, "Approved candidate retake"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("approved or published");
        verify(attemptRepository, never()).save(any());
        verifyNoInteractions(deviceLeaseRepository);
    }

    @Test
    void refusesRetakeUntilTheSubmittedLeaseHasBeenSecurelyReleased() {
        ResetFixture fixture = givenReset(AssessmentAttemptResultStatus.DRAFT, 1, 2);
        when(fixture.lease().getStatus()).thenReturn(AssessmentDeviceLeaseStatus.SUBMITTED_PENDING_RELEASE);

        assertThatThrownBy(() -> service.resetAttempt(ATTEMPT_ID, "Approved candidate retake"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("confirmed secure release");
        verify(attemptRepository, never()).save(any());
    }

    @Test
    void hidesAttemptsOutsideTheActiveOrganizationAndBranch() {
        when(access.organizationId()).thenReturn(ORGANIZATION_ID);
        when(access.branchId()).thenReturn(BRANCH_ID);
        when(attemptRepository.findByIdAndOrganizationIdAndBranchId(
                ATTEMPT_ID, ORGANIZATION_ID, BRANCH_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resetAttempt(ATTEMPT_ID, "Approved candidate retake"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Assessment attempt not found");
        verifyNoInteractions(candidateRepository, assessmentAccess, resultRepository);
    }

    @Test
    void rejectsAnActiveAttemptBoundToAnotherLeaseInsteadOfResumingIt() {
        AssessmentDeviceLease lease = mock(AssessmentDeviceLease.class);
        AssessmentCandidate candidate = candidate();
        AssessmentAttempt active = new AssessmentAttempt();
        active.setDeviceLeaseId(UUID.randomUUID());
        active.setOrganizationId(ORGANIZATION_ID);
        active.setBranchId(BRANCH_ID);
        active.setSession(session());
        active.setCandidate(candidate);
        when(deviceService.requireCandidateAccessForAttempt(CANDIDATE_TOKEN, DEVICE_TOKEN, SESSION_ID))
                .thenReturn(lease);
        when(lease.getPracticeMode()).thenReturn(false);
        when(lease.getStatus()).thenReturn(AssessmentDeviceLeaseStatus.IN_USE);
        when(lease.getCandidate()).thenReturn(candidate);
        when(lease.getOrganizationId()).thenReturn(ORGANIZATION_ID);
        when(lease.getBranchId()).thenReturn(BRANCH_ID);
        when(candidateRepository.findForAttemptPolicy(
                SESSION_ID, CANDIDATE_ID, ORGANIZATION_ID, BRANCH_ID)).thenReturn(Optional.of(candidate));
        when(attemptRepository.findActiveForUpdate(
                SESSION_ID, CANDIDATE_ID, AssessmentAttemptStatus.IN_PROGRESS)).thenReturn(Optional.of(active));
        when(lease.getId()).thenReturn(LEASE_ID);
        AssessmentSession leaseSession = session();
        when(lease.getSession()).thenReturn(leaseSession);

        assertThatThrownBy(() -> service.start(SESSION_ID, CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("different candidate device session");
    }

    @Test
    void staffResetEndpointRequiresItsDedicatedPermission() throws Exception {
        Method reset = AssessmentResultController.class.getMethod(
                "reset", UUID.class,
                com.empuci.school_mgt_system.modules.academic.assessment.dto.request
                        .AssessmentAttemptResetRequest.class);

        assertThat(reset.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_ATTEMPT_RESET')");
    }

    @Test
    void candidateAndAttemptRowsAreLockedToSerializeStartAndResetRequests() throws Exception {
        Lock candidateLock = AssessmentCandidateRepository.class
                .getMethod("findForAttemptPolicy", UUID.class, UUID.class, UUID.class, UUID.class)
                .getAnnotation(Lock.class);
        Lock activeAttemptLock = AssessmentAttemptRepository.class
                .getMethod("findActiveForUpdate", UUID.class, UUID.class, AssessmentAttemptStatus.class)
                .getAnnotation(Lock.class);

        assertThat(candidateLock.value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
        assertThat(activeAttemptLock.value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
    }

    private void givenStart(long attempts, String paperJson) {
        givenStart(attempts, paperJson, false);
    }

    private void givenStart(long attempts, String paperJson, boolean practiceMode) {
        AssessmentSession session = session();
        AssessmentCandidate candidate = candidate();
        AssessmentDeviceLease lease = mock(AssessmentDeviceLease.class);
        AssessmentComputer computer = mock(AssessmentComputer.class);
        AssessmentCandidatePaper paper = mock(AssessmentCandidatePaper.class);
        when(deviceService.requireCandidateAccessForAttempt(CANDIDATE_TOKEN, DEVICE_TOKEN, SESSION_ID))
                .thenReturn(lease);
        when(lease.getPracticeMode()).thenReturn(practiceMode);
        when(lease.getStatus()).thenReturn(AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED);
        when(lease.getId()).thenReturn(LEASE_ID);
        when(lease.getOrganizationId()).thenReturn(ORGANIZATION_ID);
        when(lease.getBranchId()).thenReturn(BRANCH_ID);
        when(lease.getSession()).thenReturn(session);
        when(lease.getCandidate()).thenReturn(candidate);
        when(lease.getComputer()).thenReturn(computer);
        when(computer.getId()).thenReturn(UUID.randomUUID());
        when(candidateRepository.findForAttemptPolicy(
                SESSION_ID, CANDIDATE_ID, ORGANIZATION_ID, BRANCH_ID)).thenReturn(Optional.of(candidate));
        when(attemptRepository.findActiveForUpdate(
                SESSION_ID, CANDIDATE_ID, AssessmentAttemptStatus.IN_PROGRESS)).thenReturn(Optional.empty());
        when(candidatePaperRepository.findByCandidateIdAndSnapshotVersionId(CANDIDATE_ID, VERSION_ID))
                .thenReturn(Optional.of(paper));
        when(candidatePaperRepository.findById(PAPER_ID)).thenReturn(Optional.of(paper));
        when(paper.getId()).thenReturn(PAPER_ID);
        when(paper.getPaperJson()).thenReturn(paperJson);
        when(attemptRepository.countBySessionIdAndCandidateId(SESSION_ID, CANDIDATE_ID)).thenReturn(attempts);
        when(attemptRepository.countBySessionIdAndCandidateIdAndIsPracticeFalse(
                SESSION_ID, CANDIDATE_ID)).thenReturn(attempts);
        when(attemptRepository.save(any(AssessmentAttempt.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private ResetFixture givenReset(
            AssessmentAttemptResultStatus resultStatus, long attempts, int maxAttempts) {
        AssessmentSession session = session();
        AssessmentCandidate candidate = candidate();
        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setId(ATTEMPT_ID);
        attempt.setOrganizationId(ORGANIZATION_ID);
        attempt.setBranchId(BRANCH_ID);
        attempt.setSession(session);
        attempt.setCandidate(candidate);
        attempt.setCandidatePaperId(PAPER_ID);
        attempt.setDeviceLeaseId(LEASE_ID);
        attempt.setAttemptNumber((int) attempts);
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);

        AssessmentAttemptResult result = new AssessmentAttemptResult();
        result.setId(UUID.randomUUID());
        result.setAttemptId(ATTEMPT_ID);
        result.setOrganizationId(ORGANIZATION_ID);
        result.setBranchId(BRANCH_ID);
        result.setStatus(resultStatus);

        AssessmentCandidatePaper paper = mock(AssessmentCandidatePaper.class);
        when(paper.getPaperJson()).thenReturn(
                "{\"durationMinutes\":60,\"maxAttempts\":" + maxAttempts + ",\"sections\":[]}");
        AssessmentDeviceLease lease = mock(AssessmentDeviceLease.class);
        User actor = mock(User.class);
        OffsetDateTime submittedAt = OffsetDateTime.now();
        when(access.organizationId()).thenReturn(ORGANIZATION_ID);
        when(access.branchId()).thenReturn(BRANCH_ID);
        when(access.currentActor()).thenReturn(actor);
        when(actor.getId()).thenReturn(ACTOR_ID);
        when(attemptRepository.findByIdAndOrganizationIdAndBranchId(
                ATTEMPT_ID, ORGANIZATION_ID, BRANCH_ID)).thenReturn(Optional.of(attempt));
        when(candidateRepository.findForAttemptPolicy(
                SESSION_ID, CANDIDATE_ID, ORGANIZATION_ID, BRANCH_ID)).thenReturn(Optional.of(candidate));
        when(attemptRepository.findForUpdate(ATTEMPT_ID, ORGANIZATION_ID, BRANCH_ID))
                .thenReturn(Optional.of(attempt));
        when(resultRepository.findByAttemptIdAndOrganizationIdAndBranchId(
                ATTEMPT_ID, ORGANIZATION_ID, BRANCH_ID)).thenReturn(Optional.of(result));
        when(candidatePaperRepository.findByIdAndCandidateIdAndSnapshotVersionId(
                PAPER_ID, CANDIDATE_ID, VERSION_ID)).thenReturn(Optional.of(paper));
        when(attemptRepository.countBySessionIdAndCandidateId(SESSION_ID, CANDIDATE_ID))
                .thenReturn(attempts);
        when(attemptRepository.countBySessionIdAndCandidateIdAndIsPracticeFalse(
                SESSION_ID, CANDIDATE_ID)).thenReturn(attempts);
        when(attemptRepository.save(any(AssessmentAttempt.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(deviceLeaseRepository.findForUpdate(LEASE_ID, ORGANIZATION_ID, BRANCH_ID))
                .thenReturn(Optional.of(lease));
        when(lease.getSession()).thenReturn(session);
        when(lease.getCandidate()).thenReturn(candidate);
        when(lease.getOrganizationId()).thenReturn(ORGANIZATION_ID);
        when(lease.getBranchId()).thenReturn(BRANCH_ID);
        when(lease.getStatus()).thenReturn(AssessmentDeviceLeaseStatus.RELEASED);
        when(lease.getSubmissionReference()).thenReturn(ATTEMPT_ID);
        when(lease.getSubmissionConfirmedAt()).thenReturn(submittedAt);
        when(lease.getReleaseConfirmedAt()).thenReturn(submittedAt);
        when(lease.getReleaseReason()).thenReturn("SECURE_DEVICE_RELEASE");
        when(lease.getCandidateTokenHash()).thenReturn(null);
        when(lease.getCandidateTokenExpiresAt()).thenReturn(null);
        return new ResetFixture(attempt, result, lease);
    }

    private AssessmentSession session() {
        AssessmentVersion version = mock(AssessmentVersion.class);
        AssessmentSession session = mock(AssessmentSession.class);
        com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment assessment =
                mock(com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment.class);
        Organization organization = mock(Organization.class);
        Branch branch = mock(Branch.class);
        when(session.getId()).thenReturn(SESSION_ID);
        when(session.getVersion()).thenReturn(version);
        when(session.getStatus()).thenReturn(AssessmentSessionStatus.SCHEDULED);
        when(version.getId()).thenReturn(VERSION_ID);
        when(version.getStatus()).thenReturn(AssessmentVersionStatus.PUBLISHED);
        when(version.getAssessment()).thenReturn(assessment);
        when(assessment.getOrganization()).thenReturn(organization);
        when(assessment.getBranch()).thenReturn(branch);
        when(assessment.getIsActive()).thenReturn(true);
        when(organization.getId()).thenReturn(ORGANIZATION_ID);
        when(branch.getId()).thenReturn(BRANCH_ID);
        return session;
    }

    private AssessmentCandidate candidate() {
        AssessmentCandidate candidate = mock(AssessmentCandidate.class);
        AssessmentSession session = session();
        when(candidate.getId()).thenReturn(CANDIDATE_ID);
        when(candidate.getSession()).thenReturn(session);
        when(candidate.getIncluded()).thenReturn(true);
        return candidate;
    }

    private record ResetFixture(
            AssessmentAttempt attempt, AssessmentAttemptResult result, AssessmentDeviceLease lease) {}
}
