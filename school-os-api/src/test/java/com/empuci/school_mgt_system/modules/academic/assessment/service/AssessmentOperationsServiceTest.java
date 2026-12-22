package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssessmentOperationsServiceTest {

    @Mock private AssessmentSessionRepository sessionRepository;
    @Mock private AssessmentCandidateCheckInRepository checkInRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentAttemptResultRepository resultRepository;
    @Mock private AssessmentAttemptResultMarkRepository markRepository;
    @Mock private AssessmentAttendanceRepository attendanceRepository;
    @Mock private AssessmentIncidentRepository incidentRepository;
    @Mock private AssessmentCandidateRepository candidateRepository;
    @Mock private AssessmentAccessService assessmentAccess;
    @Mock private ScheduleAccessService scheduleAccess;
    @Mock private AuditService auditService;

    @InjectMocks private AssessmentOperationsService service;

    private final UUID assessmentId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final AssessmentSession session = new AssessmentSession();
    private final AssessmentAccessService.SectionScope unrestricted =
            new AssessmentAccessService.SectionScope(true, Set.of());

    @BeforeEach
    void setUp() {
        Organization organization = Organization.builder().id(organizationId)
                .name("Example School").slug("example").build();
        Branch branch = Branch.builder().id(branchId).name("Main").organization(organization).build();
        Assessment assessment = Assessment.builder().id(assessmentId)
                .organization(organization).branch(branch).build();
        AssessmentVersion version = AssessmentVersion.builder().assessment(assessment).build();
        session.setId(sessionId);
        session.setVersion(version);

        when(scheduleAccess.organizationId()).thenReturn(organizationId);
        when(scheduleAccess.branchId()).thenReturn(branchId);
        when(sessionRepository.findDetailedById(sessionId)).thenReturn(Optional.of(session));
    }

    @Test
    void summaryRequiresFullSessionVisibilityAndExcludesPracticeAttempts() {
        AssessmentCandidate candidate = AssessmentCandidate.builder()
                .id(UUID.randomUUID()).session(session).included(true).build();
        AssessmentCandidateCheckIn checkIn = AssessmentCandidateCheckIn.builder()
                .candidateId(candidate.getId()).build();
        AssessmentAttempt officialAttempt = new AssessmentAttempt();
        officialAttempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        officialAttempt.setIsPractice(false);
        AssessmentAttempt practiceAttempt = new AssessmentAttempt();
        practiceAttempt.setStatus(AssessmentAttemptStatus.IN_PROGRESS);
        practiceAttempt.setIsPractice(true);

        when(assessmentAccess.scope(AssessmentAccessService.VIEW_PERMISSION)).thenReturn(unrestricted);
        when(candidateRepository.findBySessionId(sessionId)).thenReturn(List.of(candidate));
        when(checkInRepository.findAllById(List.of(candidate.getId()))).thenReturn(List.of(checkIn));
        when(attemptRepository.findBySessionId(sessionId))
                .thenReturn(List.of(officialAttempt, practiceAttempt));
        when(attendanceRepository.findBySessionIdOrderByOccurredAtDesc(sessionId)).thenReturn(List.of());
        when(incidentRepository.findBySessionIdOrderByOccurredAtDesc(sessionId)).thenReturn(List.of());

        var summary = service.summary(assessmentId, sessionId);

        assertThat(summary.candidateCount()).isEqualTo(1);
        assertThat(summary.checkedInCount()).isEqualTo(1);
        assertThat(summary.inProgressCount()).isZero();
        assertThat(summary.submittedCount()).isEqualTo(1);
        verify(assessmentAccess).requireVisibleSession(session, unrestricted);
        verify(assessmentAccess).requireAllVisibleSessionSections(session, unrestricted);
    }

    @Test
    void summaryRejectsResourceScopedAccessToOnlyPartOfASitting() {
        when(assessmentAccess.scope(AssessmentAccessService.VIEW_PERMISSION)).thenReturn(unrestricted);
        doThrow(new ResourceNotFoundException("Assessment session not found."))
                .when(assessmentAccess).requireAllVisibleSessionSections(session, unrestricted);

        assertThatThrownBy(() -> service.summary(assessmentId, sessionId))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(candidateRepository, checkInRepository, attemptRepository,
                attendanceRepository, incidentRepository);
    }
}
