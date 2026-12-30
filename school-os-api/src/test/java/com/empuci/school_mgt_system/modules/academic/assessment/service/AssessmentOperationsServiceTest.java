package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentQuestionAnalyticsResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidatePaperRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentDeviceLeaseRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentIncidentRequest;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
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
    @Mock private AssessmentCandidatePaperRepository candidatePaperRepository;
    @Mock private AssessmentDeviceLeaseRepository deviceLeaseRepository;
    @Mock private AssessmentAccessService assessmentAccess;
    @Mock private ScheduleAccessService scheduleAccess;
    @Mock private AuditService auditService;
    @Mock private CbtNotificationService cbtNotifications;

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
                .organization(organization).branch(branch).name("Final examination").build();
        AssessmentVersion version = AssessmentVersion.builder().assessment(assessment).build();
        session.setId(sessionId);
        session.setVersion(version);
        session.setSubject(Subject.builder().name("Mathematics").code("MATH").build());
        session.setAssessmentDate(LocalDate.of(2026, 12, 26));
        session.setStartTime(LocalTime.of(9, 0));

        when(scheduleAccess.organizationId()).thenReturn(organizationId);
        when(scheduleAccess.branchId()).thenReturn(branchId);
        when(sessionRepository.findDetailedById(sessionId)).thenReturn(Optional.of(session));
    }

    @Test
    void summaryExcludesPracticeAttempts() {
        AssessmentCandidate candidate = AssessmentCandidate.builder()
                .id(UUID.randomUUID()).session(session).included(true).build();
        AssessmentCandidateCheckIn checkIn = AssessmentCandidateCheckIn.builder()
                .candidateId(candidate.getId()).build();
        AssessmentAttempt officialAttempt = attempt(candidate, false);
        AssessmentAttempt practiceAttempt = attempt(candidate, true);
        practiceAttempt.setStatus(AssessmentAttemptStatus.IN_PROGRESS);

        when(assessmentAccess.scope(AssessmentAccessService.VIEW_PERMISSION)).thenReturn(unrestricted);
        when(assessmentAccess.isVisibleCandidate(candidate, unrestricted, session)).thenReturn(true);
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
    }

    @Test
    void summaryOnlyCountsCandidatesAndAttemptsInTheVisibleSubjectSection() {
        UUID sectionId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        Subject subject = Subject.builder().id(subjectId).name("Mathematics").code("MATH").build();
        session.setSubject(subject);
        ClassSection section = ClassSection.builder().id(sectionId).isActive(true).build();
        AssessmentAccessService.SectionScope mathScope =
                new AssessmentAccessService.SectionScope(false, Set.of(sectionId), true,
                        Set.of(new AssessmentAccessService.SectionSubject(sectionId, subjectId)));
        AssessmentCandidate visible = candidate(UUID.randomUUID(), "ADM-1");
        visible.getStudentProfile().setCurrentClassSection(section);
        AssessmentCandidate hidden = candidate(UUID.randomUUID(), "ADM-2");
        hidden.getStudentProfile().setCurrentClassSection(
                ClassSection.builder().id(UUID.randomUUID()).isActive(true).build());
        AssessmentAttempt visibleAttempt = attempt(visible, false);
        AssessmentAttempt hiddenAttempt = attempt(hidden, false);
        AssessmentAttempt practiceAttempt = attempt(visible, true);
        AssessmentCandidateCheckIn visibleCheckIn = AssessmentCandidateCheckIn.builder()
                .candidateId(visible.getId()).build();

        when(assessmentAccess.scope(AssessmentAccessService.VIEW_PERMISSION)).thenReturn(mathScope);
        when(assessmentAccess.isVisibleCandidate(visible, mathScope, session)).thenReturn(true);
        when(assessmentAccess.isVisibleCandidate(hidden, mathScope, session)).thenReturn(false);
        when(candidateRepository.findBySessionId(sessionId)).thenReturn(List.of(visible, hidden));
        when(checkInRepository.findAllById(List.of(visible.getId()))).thenReturn(List.of(visibleCheckIn));
        when(attemptRepository.findBySessionId(sessionId))
                .thenReturn(List.of(visibleAttempt, hiddenAttempt, practiceAttempt));
        when(attendanceRepository.findBySessionIdOrderByOccurredAtDesc(sessionId)).thenReturn(List.of());
        when(incidentRepository.findBySessionIdOrderByOccurredAtDesc(sessionId)).thenReturn(List.of());

        var summary = service.summary(assessmentId, sessionId);

        assertThat(summary.candidateCount()).isEqualTo(1);
        assertThat(summary.checkedInCount()).isEqualTo(1);
        assertThat(summary.submittedCount()).isEqualTo(1);
        verify(assessmentAccess, never()).requireAllVisibleSessionSections(session, mathScope);
    }

    @Test
    void questionAnalyticsOnlyReadsOfficialMarksForVisibleSubjectCandidates() {
        UUID sectionId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        AssessmentAccessService.SectionScope mathScope =
                new AssessmentAccessService.SectionScope(false, Set.of(sectionId), true,
                        Set.of(new AssessmentAccessService.SectionSubject(sectionId, subjectId)));
        AssessmentCandidate visible = candidate(UUID.randomUUID(), "ADM-1");
        AssessmentCandidate hidden = candidate(UUID.randomUUID(), "ADM-2");
        AssessmentAttempt visibleAttempt = attempt(visible, false);
        AssessmentAttempt hiddenAttempt = attempt(hidden, false);
        AssessmentAttempt practiceAttempt = attempt(visible, true);
        AssessmentAttemptResult result = new AssessmentAttemptResult();
        result.setId(UUID.randomUUID());
        AssessmentAttemptResultMark mark = new AssessmentAttemptResultMark();
        mark.setQuestionNumber(1);
        mark.setMarkingStatus(AssessmentAttemptMarkingStatus.AUTO_MARKED);
        mark.setAwardedMarks(java.math.BigDecimal.ONE);
        mark.setMaximumMarks(java.math.BigDecimal.ONE);

        when(assessmentAccess.scope(AssessmentAccessService.VIEW_PERMISSION)).thenReturn(mathScope);
        when(assessmentAccess.isVisibleCandidate(visible, mathScope, session)).thenReturn(true);
        when(assessmentAccess.isVisibleCandidate(hidden, mathScope, session)).thenReturn(false);
        when(candidateRepository.findBySessionId(sessionId)).thenReturn(List.of(visible, hidden));
        when(attemptRepository.findBySessionId(sessionId))
                .thenReturn(List.of(visibleAttempt, hiddenAttempt, practiceAttempt));
        when(resultRepository.findByAttemptId(visibleAttempt.getId())).thenReturn(Optional.of(result));
        when(markRepository.findByResultIdOrderByQuestionNumberAsc(result.getId()))
                .thenReturn(List.of(mark));

        var analytics = service.questionAnalytics(assessmentId, sessionId);

        assertThat(analytics).singleElement()
                .extracting(AssessmentQuestionAnalyticsResponse::candidateCount)
                .isEqualTo(1L);
        verify(resultRepository, never()).findByAttemptId(hiddenAttempt.getId());
        verify(resultRepository, never()).findByAttemptId(practiceAttempt.getId());
    }

    @Test
    void listsOfficialAttemptsForReviewersWithoutRequiringResetPermission() {
        AssessmentCandidate candidate = candidate(UUID.randomUUID(), "ADM-1");
        AssessmentCandidate otherSubjectCandidate = candidate(UUID.randomUUID(), "ADM-2");
        AssessmentAttempt official = attempt(candidate, false);
        AssessmentAttempt otherSubjectOfficial = attempt(otherSubjectCandidate, false);
        AssessmentAttempt practice = attempt(candidate, true);
        UUID sectionId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        AssessmentAccessService.SectionScope mathScope =
                new AssessmentAccessService.SectionScope(false, Set.of(sectionId), true,
                        Set.of(new AssessmentAccessService.SectionSubject(sectionId, subjectId)));
        var permissions = new String[] {
                "ASSESSMENT_ATTEMPT_RESET",
                AssessmentAccessService.VIEW_PERMISSION,
                AssessmentAccessService.INVIGILATOR_PERMISSION,
                "ASSESSMENT_MARK_SUBMIT",
                "ASSESSMENT_MODERATE_RESULTS",
                "ASSESSMENT_APPROVE_RESULTS",
                "ASSESSMENT_PUBLISH_RESULTS",
                "ASSESSMENT_CORRECT_RESULTS",
        };
        when(assessmentAccess.scopeAny(permissions)).thenReturn(mathScope);
        when(assessmentAccess.isVisibleCandidate(candidate, mathScope, session)).thenReturn(true);
        when(assessmentAccess.isVisibleCandidate(otherSubjectCandidate, mathScope, session))
                .thenReturn(false);
        when(candidateRepository.findDetailedBySessionId(sessionId))
                .thenReturn(List.of(candidate, otherSubjectCandidate));
        when(attemptRepository.findBySessionId(sessionId))
                .thenReturn(List.of(official, otherSubjectOfficial, practice));
        when(candidatePaperRepository.findById(official.getCandidatePaperId())).thenReturn(Optional.empty());

        var rows = service.attempts(assessmentId, sessionId);

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().attemptId()).isEqualTo(official.getId());
        assertThat(rows.getFirst().candidateId()).isEqualTo(candidate.getId());
        verify(assessmentAccess).scopeAny(permissions);
        verify(assessmentAccess, never()).scope("ASSESSMENT_ATTEMPT_RESET");
    }

    @Test
    void recordsOptionalCandidateAndAttemptLinksForAnIncident() {
        UUID candidateId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        AssessmentCandidate candidate = candidate(candidateId, "ADM-1");
        AssessmentAttempt attempt = attempt(candidate, false);
        attempt.setId(attemptId);
        User reporter = new User();
        reporter.setId(UUID.randomUUID());
        when(scheduleAccess.currentActor()).thenReturn(reporter);
        when(assessmentAccess.scope(AssessmentAccessService.INVIGILATOR_PERMISSION))
                .thenReturn(unrestricted);
        when(candidateRepository.findById(candidateId)).thenReturn(Optional.of(candidate));
        when(attemptRepository.findByIdAndOrganizationIdAndBranchId(
                attemptId, organizationId, branchId)).thenReturn(Optional.of(attempt));
        when(incidentRepository.save(any(AssessmentIncident.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.recordIncident(assessmentId, sessionId,
                new AssessmentIncidentRequest(
                        candidateId, attemptId, AssessmentIncidentType.CONNECTIVITY,
                        "The candidate computer lost network access for two minutes.", null));

        assertThat(response.candidateId()).isEqualTo(candidateId);
        assertThat(response.attemptId()).isEqualTo(attemptId);
        assertThat(response.status()).isEqualTo(AssessmentIncidentStatus.OPEN);
        verify(cbtNotifications).notifyIncident(
                org.mockito.ArgumentMatchers.eq(session.getVersion().getAssessment().getOrganization()),
                org.mockito.ArgumentMatchers.eq(session.getVersion().getAssessment().getBranch()),
                org.mockito.ArgumentMatchers.any(AssessmentIncident.class));
    }

    private AssessmentCandidate candidate(UUID id, String admissionNumber) {
        StudentProfile student = new StudentProfile();
        student.setId(UUID.randomUUID());
        student.setAdmissionNumber(admissionNumber);
        student.setFirstName("Ada");
        student.setOtherNames("");
        student.setLastName("Learner");
        return AssessmentCandidate.builder()
                .id(id)
                .session(session)
                .studentProfile(student)
                .included(true)
                .build();
    }

    private AssessmentAttempt attempt(AssessmentCandidate candidate, boolean practice) {
        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setId(UUID.randomUUID());
        attempt.setOrganizationId(organizationId);
        attempt.setBranchId(branchId);
        attempt.setSession(session);
        attempt.setCandidate(candidate);
        attempt.setCandidatePaperId(UUID.randomUUID());
        attempt.setAttemptNumber(1);
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        attempt.setDeadlineAt(OffsetDateTime.now());
        attempt.setIsPractice(practice);
        return attempt;
    }
}
