package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentAttemptResumeTest {

    private static final UUID ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID BRANCH_ID = UUID.randomUUID();
    private static final UUID SESSION_ID = UUID.randomUUID();
    private static final UUID CANDIDATE_ID = UUID.randomUUID();
    private static final UUID LEASE_ID = UUID.randomUUID();
    private static final UUID ATTEMPT_ID = UUID.randomUUID();
    private static final UUID PAPER_ID = UUID.randomUUID();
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
    void rejectsResumeWhenThePublishedSessionIsNoLongerEligible() {
        AssessmentDeviceLease lease = mock(AssessmentDeviceLease.class);
        AssessmentSession session = mock(AssessmentSession.class);
        AssessmentCandidate candidate = mock(AssessmentCandidate.class);
        AssessmentAttempt attempt = mock(AssessmentAttempt.class);
        AssessmentVersion assessmentVersion = mock(AssessmentVersion.class);
        com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment assessment =
                mock(com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment.class);
        Organization organization = mock(Organization.class);
        Branch branch = mock(Branch.class);

        when(deviceService.requireCandidateAccess(CANDIDATE_TOKEN, DEVICE_TOKEN)).thenReturn(lease);
        when(lease.getId()).thenReturn(LEASE_ID);
        when(lease.getStatus()).thenReturn(AssessmentDeviceLeaseStatus.IN_USE);
        when(lease.getOrganizationId()).thenReturn(ORGANIZATION_ID);
        when(lease.getBranchId()).thenReturn(BRANCH_ID);
        when(lease.getSession()).thenReturn(session);
        when(lease.getCandidate()).thenReturn(candidate);
        when(session.getId()).thenReturn(SESSION_ID);
        when(session.getStatus()).thenReturn(AssessmentSessionStatus.CANCELLED);
        when(session.getVersion()).thenReturn(assessmentVersion);
        when(assessmentVersion.getStatus()).thenReturn(AssessmentVersionStatus.PUBLISHED);
        when(assessmentVersion.getAssessment()).thenReturn(assessment);
        when(assessment.getOrganization()).thenReturn(organization);
        when(assessment.getBranch()).thenReturn(branch);
        when(assessment.getIsActive()).thenReturn(true);
        when(organization.getId()).thenReturn(ORGANIZATION_ID);
        when(branch.getId()).thenReturn(BRANCH_ID);
        when(candidate.getId()).thenReturn(CANDIDATE_ID);
        when(candidate.getIncluded()).thenReturn(true);
        when(attemptRepository.findActiveForUpdate(
                SESSION_ID, CANDIDATE_ID, AssessmentAttemptStatus.IN_PROGRESS))
                .thenReturn(Optional.of(attempt));
        when(attempt.getDeviceLeaseId()).thenReturn(LEASE_ID);
        when(attempt.getOrganizationId()).thenReturn(ORGANIZATION_ID);
        when(attempt.getBranchId()).thenReturn(BRANCH_ID);
        when(attempt.getSession()).thenReturn(session);
        when(attempt.getCandidate()).thenReturn(candidate);
        when(attempt.getStatus()).thenReturn(AssessmentAttemptStatus.IN_PROGRESS);

        assertThatThrownBy(() -> service.resume(CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(com.empuci.school_mgt_system.common.exception.ConflictException.class)
                .hasMessageContaining("no longer published");
    }

    @Test
    void resumesTheLeaseBoundAttemptWithPersistedAnswersAndServerDeadline() {
        OffsetDateTime deadline = OffsetDateTime.now().plusHours(1);
        AssessmentDeviceLease lease = mock(AssessmentDeviceLease.class);
        AssessmentSession session = mock(AssessmentSession.class);
        AssessmentCandidate candidate = mock(AssessmentCandidate.class);
        AssessmentAttempt attempt = mock(AssessmentAttempt.class);
        AssessmentCandidatePaper paper = mock(AssessmentCandidatePaper.class);
        AssessmentAttemptAnswer answer = mock(AssessmentAttemptAnswer.class);
        AssessmentVersion assessmentVersion = mock(AssessmentVersion.class);
        com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment assessment =
                mock(com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment.class);
        Organization organization = mock(Organization.class);
        Branch branch = mock(Branch.class);

        when(deviceService.requireCandidateAccess(CANDIDATE_TOKEN, DEVICE_TOKEN)).thenReturn(lease);
        when(lease.getId()).thenReturn(LEASE_ID);
        when(lease.getStatus()).thenReturn(AssessmentDeviceLeaseStatus.IN_USE);
        when(lease.getOrganizationId()).thenReturn(ORGANIZATION_ID);
        when(lease.getBranchId()).thenReturn(BRANCH_ID);
        when(lease.getSession()).thenReturn(session);
        when(lease.getCandidate()).thenReturn(candidate);
        when(session.getId()).thenReturn(SESSION_ID);
        when(session.getStatus()).thenReturn(AssessmentSessionStatus.SCHEDULED);
        when(session.getVersion()).thenReturn(assessmentVersion);
        when(assessmentVersion.getStatus()).thenReturn(AssessmentVersionStatus.PUBLISHED);
        when(assessmentVersion.getAssessment()).thenReturn(assessment);
        when(assessment.getOrganization()).thenReturn(organization);
        when(assessment.getBranch()).thenReturn(branch);
        when(assessment.getIsActive()).thenReturn(true);
        when(organization.getId()).thenReturn(ORGANIZATION_ID);
        when(branch.getId()).thenReturn(BRANCH_ID);
        when(candidate.getId()).thenReturn(CANDIDATE_ID);
        when(candidate.getIncluded()).thenReturn(true);
        when(attemptRepository.findActiveForUpdate(
                SESSION_ID, CANDIDATE_ID, AssessmentAttemptStatus.IN_PROGRESS))
                .thenReturn(Optional.of(attempt));
        when(attempt.getDeviceLeaseId()).thenReturn(LEASE_ID);
        when(attempt.getOrganizationId()).thenReturn(ORGANIZATION_ID);
        when(attempt.getBranchId()).thenReturn(BRANCH_ID);
        when(attempt.getId()).thenReturn(ATTEMPT_ID);
        when(attempt.getSession()).thenReturn(session);
        when(attempt.getCandidate()).thenReturn(candidate);
        when(attempt.getCandidatePaperId()).thenReturn(PAPER_ID);
        when(attempt.getAttemptNumber()).thenReturn(1);
        when(attempt.getCurrentQuestionNumber()).thenReturn(2);
        when(attempt.getStatus()).thenReturn(AssessmentAttemptStatus.IN_PROGRESS);
        when(attempt.getStartedAt()).thenReturn(deadline.minusMinutes(30));
        when(attempt.getDeadlineAt()).thenReturn(deadline);
        when(candidatePaperRepository.findById(PAPER_ID)).thenReturn(Optional.of(paper));
        when(paper.getPaperJson()).thenReturn("{\"maxAttempts\":1,\"navigationMode\":\"FREE\",\"sections\":[]}");
        when(answerRepository.findByAttemptIdOrderByQuestionNumberAsc(ATTEMPT_ID))
                .thenReturn(List.of(answer));
        when(answer.getAttemptId()).thenReturn(ATTEMPT_ID);
        when(answer.getQuestionNumber()).thenReturn(2);
        when(answer.getQuestionVersionId()).thenReturn(UUID.randomUUID());
        when(answer.getAnswerJson()).thenReturn("{\"text\":\"saved response\"}");
        when(answer.getSyncVersion()).thenReturn(4L);
        when(answer.getUpdatedAt()).thenReturn(deadline.minusMinutes(5));

        var resumed = service.resume(CANDIDATE_TOKEN, DEVICE_TOKEN);

        assertThat(resumed.attempt().attemptId()).isEqualTo(ATTEMPT_ID);
        assertThat(resumed.attempt().deadlineAt()).isEqualTo(deadline);
        assertThat(resumed.answers()).singleElement().satisfies(saved -> {
            assertThat(saved.questionNumber()).isEqualTo(2);
            assertThat(saved.answer()).containsEntry("text", "saved response");
            assertThat(saved.syncVersion()).isEqualTo(4L);
        });
        verify(deviceService).requireCandidateAccess(CANDIDATE_TOKEN, DEVICE_TOKEN);
    }

    @Test
    void doesNotResumeWhenTheLeaseHasNoActiveAttempt() {
        AssessmentDeviceLease lease = mock(AssessmentDeviceLease.class);
        AssessmentSession session = mock(AssessmentSession.class);
        AssessmentCandidate candidate = mock(AssessmentCandidate.class);
        when(deviceService.requireCandidateAccess(CANDIDATE_TOKEN, DEVICE_TOKEN)).thenReturn(lease);
        when(lease.getSession()).thenReturn(session);
        when(lease.getCandidate()).thenReturn(candidate);
        when(session.getId()).thenReturn(SESSION_ID);
        when(candidate.getId()).thenReturn(CANDIDATE_ID);
        when(attemptRepository.findActiveForUpdate(
                SESSION_ID, CANDIDATE_ID, AssessmentAttemptStatus.IN_PROGRESS))
                .thenReturn(Optional.empty());
        when(attemptRepository.findFirstBySessionIdAndCandidateIdOrderByAttemptNumberDesc(
                SESSION_ID, CANDIDATE_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resume(CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("No active examination attempt");
        verifyNoInteractions(answerRepository);
    }
}
