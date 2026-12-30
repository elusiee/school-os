package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttempt;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidateCheckIn;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCheckInVerificationMethod;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardConfigResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardPresentationResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateCheckInRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentAttemptRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentDeviceLeaseRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.service.StudentIdCardService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentCandidateCheckInServiceTest {

    @Mock
    private AssessmentSessionRepository sessionRepository;
    @Mock
    private AssessmentCandidateRepository candidateRepository;
    @Mock
    private AssessmentAttemptRepository attemptRepository;
    @Mock
    private AssessmentCandidateCheckInRepository checkInRepository;
    @Mock
    private AssessmentDeviceLeaseRepository leaseRepository;
    @Mock
    private AssessmentInvigilatorRepository invigilatorRepository;
    @Mock
    private StudentIdCardService studentIdCardService;
    @Mock
    private AssessmentAccessService accessControl;
    @Mock
    private AssessmentInvigilatorAssignmentAccessService invigilatorAccess;
    @Mock
    private ScheduleAccessService access;
    @Mock
    private AuditService audit;

    @InjectMocks
    private AssessmentCandidateCheckInService service;

    private final UUID assessmentId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID candidateId = UUID.randomUUID();
    private final String cardToken = "A".repeat(43);
    private User actor;
    private StudentProfile student;
    private AssessmentCandidate candidate;

    @BeforeEach
    void setUp() {
        actor = new User();
        actor.setId(actorId);
        actor.setIsActive(true);
        actor.setIsArchived(false);
        student = new StudentProfile();
        student.setId(studentId);
        student.setAdmissionNumber("ADM-1");
        student.setFirstName("Ada");
        student.setLastName("Learner");
        candidate = AssessmentCandidate.builder()
                .id(candidateId)
                .studentProfile(student)
                .included(true)
                .build();

        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(access.currentActor()).thenReturn(actor);
    }

    @Test
    void checksInOnlyAnAllocatedCandidateAfterVerifyingTheAssignedInvigilatorAndCard() {
        allowEligibleSession();
        allowAssignedInvigilatorAndValidCard();
        when(checkInRepository.existsById(candidateId)).thenReturn(false);
        when(checkInRepository.save(any(AssessmentCandidateCheckIn.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.checkIn(assessmentId, sessionId, cardToken);

        assertThat(response.candidateId()).isEqualTo(candidateId);
        assertThat(response.sessionId()).isEqualTo(sessionId);
        assertThat(response.studentProfileId()).isEqualTo(studentId);
        assertThat(response.admissionNumber()).isEqualTo("ADM-1");
        assertThat(response.candidateName()).isEqualTo("Ada Learner");
        assertThat(response.checkedInBy()).isEqualTo(actorId);
        assertThat(response.studentIdCardVersion()).isEqualTo(3);
        assertThat(response.checkedInAt()).isNotNull();
        verify(checkInRepository).save(any(AssessmentCandidateCheckIn.class));
        verify(audit).record(actor, branchId, "ASSESSMENT_CANDIDATE_CHECKED_IN",
                "ASSESSMENT_CANDIDATE", candidateId,
                "sessionId=" + sessionId + "; cardVersion=3; visualConfirmed=true");
    }

    @Test
    void previewsVerifiedCandidateIdentityWithoutCheckingInOrReturningTheQrToken() {
        allowEligibleSession();
        allowAssignedInvigilatorAndValidCard();
        when(checkInRepository.existsById(candidateId)).thenReturn(false);
        when(studentIdCardService.assessmentPresentation(any()))
                .thenReturn(new StudentIdCardPresentationResponse(
                        3, "Ada Learner", "ADM-1", "Central", "Blue", "School",
                        null, StudentIdCardConfigResponse.defaults()));

        var response = service.previewIdentity(assessmentId, sessionId, cardToken);

        assertThat(response.studentName()).isEqualTo("Ada Learner");
        assertThat(response.admissionNumber()).isEqualTo("ADM-1");
        assertThat(response.idCard().cardVersion()).isEqualTo(3);
        assertThat(response.getClass().getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName)
                .doesNotContain("studentCardToken", "token");
        verify(checkInRepository, never()).save(any());
        verify(audit).record(actor, branchId, "ASSESSMENT_CANDIDATE_IDENTITY_PREVIEWED",
                "ASSESSMENT_CANDIDATE", candidateId,
                "sessionId=" + sessionId + "; cardVersion=3");
    }

    @Test
    void invalidCardCannotOpenIdentityPreview() {
        allowEligibleSession();
        when(studentIdCardService.verifyActiveCardToken(cardToken, organizationId, branchId))
                .thenThrow(new ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Student ID card is invalid"));

        assertThatThrownBy(() -> service.previewIdentity(assessmentId, sessionId, cardToken))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Student ID card is invalid");

        verify(candidateRepository, never()).findForCheckIn(sessionId, studentId);
        verify(checkInRepository, never()).save(any());
    }

    @Test
    void rejectedIdentityIsAuditedWithoutCreatingCheckIn() {
        allowEligibleSession();
        when(candidateRepository.findForManualCheckIn(sessionId, candidateId))
                .thenReturn(Optional.of(candidate));

        service.rejectIdentity(assessmentId, sessionId, candidateId);

        verify(audit).record(actor, branchId, "ASSESSMENT_CANDIDATE_IDENTITY_REJECTED",
                "ASSESSMENT_CANDIDATE", candidateId, "sessionId=" + sessionId);
        verify(checkInRepository, never()).save(any());
    }

    @Test
    void doesNotValidateOrRecordCardForAnUnassignedInvigilator() {
        allowEligibleSession();
        when(invigilatorAccess.requireAssignedSession(assessmentId, sessionId, actor))
                .thenThrow(new ResponseStatusException(
                        org.springframework.http.HttpStatus.FORBIDDEN,
                        "Only an invigilator assigned to this session can operate it."));

        assertThatThrownBy(() -> service.checkIn(assessmentId, sessionId, cardToken))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Only an invigilator assigned");

        verify(studentIdCardService, never()).verifyActiveCardToken(any(), any(), any());
        verify(checkInRepository, never()).save(any());
    }

    @Test
    void rejectsInactiveInvigilators() {
        actor.setIsActive(false);

        assertThatThrownBy(() -> service.checkIn(assessmentId, sessionId, cardToken))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Only an active invigilator");

        verify(sessionRepository, never()).findDetailedById(sessionId);
        verify(studentIdCardService, never()).verifyActiveCardToken(any(), any(), any());
    }

    @Test
    void rejectsCheckInForUnpublishedOrNonScheduledSessionsBeforeCardVerification() {
        allowEligibleSession();
        AssessmentSession session = sessionRepository.findDetailedById(sessionId).orElseThrow();
        session.getVersion().setStatus(AssessmentVersionStatus.DRAFT);

        assertThatThrownBy(() -> service.checkIn(assessmentId, sessionId, cardToken))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("published, scheduled");

        verify(studentIdCardService, never()).verifyActiveCardToken(any(), any(), any());
        verify(checkInRepository, never()).save(any());
    }

    @Test
    void rejectsCheckInForAnInactiveAssessment() {
        allowEligibleSession();
        AssessmentSession session = sessionRepository.findDetailedById(sessionId).orElseThrow();
        session.getVersion().getAssessment().setIsActive(false);

        assertThatThrownBy(() -> service.checkIn(assessmentId, sessionId, cardToken))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("active assessment");

        verify(studentIdCardService, never()).verifyActiveCardToken(any(), any(), any());
        verify(checkInRepository, never()).save(any());
    }

    @Test
    void refusesExcludedCandidatesAndRepeatCheckIns() {
        allowEligibleSession();
        allowAssignedInvigilatorAndValidCard();
        candidate.setIncluded(false);
        assertThatThrownBy(() -> service.checkIn(assessmentId, sessionId, cardToken))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("not allocated");
        verify(checkInRepository, never()).existsById(candidateId);

        candidate.setIncluded(true);
        when(checkInRepository.existsById(candidateId)).thenReturn(true);
        assertThatThrownBy(() -> service.checkIn(assessmentId, sessionId, cardToken))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already been checked in");
        verify(checkInRepository, never()).save(any());
    }

    @Test
    void manualExceptionRequiresAReasonAndNeverValidatesOrStoresACardToken() {
        allowEligibleSession();
        when(candidateRepository.findForManualCheckIn(sessionId, candidateId))
                .thenReturn(Optional.of(candidate));
        when(checkInRepository.existsById(candidateId)).thenReturn(false);
        when(checkInRepository.save(any(AssessmentCandidateCheckIn.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.checkInManually(assessmentId, sessionId, candidateId, "Card unavailable");

        assertThat(response.verificationMethod()).isEqualTo("MANUAL_EXCEPTION");
        assertThat(response.studentIdCardVersion()).isNull();
        assertThat(response.manualReason()).isEqualTo("Card unavailable");
        verify(studentIdCardService, never()).verifyActiveCardToken(any(), any(), any());
        verify(audit).record(actor, branchId, "ASSESSMENT_CANDIDATE_MANUAL_CHECK_IN",
                "ASSESSMENT_CANDIDATE", candidateId,
                "sessionId=" + sessionId + "; reason=Card unavailable");
    }

    @Test
    void cardCheckInRequiresInvigilatorVisualConfirmation() {
        assertThatThrownBy(() -> service.checkIn(
                assessmentId, sessionId, "A".repeat(44), false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("visual confirmation");
        verify(studentIdCardService, never()).verifyActiveCardToken(anyString(), any(), any());
        verify(checkInRepository, never()).save(any());
    }

    @Test
    void rejectsBlankManualExceptionReasonBeforeWriting() {
        allowEligibleSession();
        when(invigilatorRepository.findBySessionIdAndUserId(sessionId, actorId))
                .thenReturn(Optional.of(new AssessmentInvigilator()));

        assertThatThrownBy(() -> service.checkInManually(assessmentId, sessionId, candidateId, "  "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("reason");

        verify(checkInRepository, never()).save(any());
    }

    @Test
    void listsOnlyVisibleIncludedCandidatesAndShowsVerificationMethod() {
        allowEligibleSession();
        var scope = new AssessmentAccessService.SectionScope(true, Set.of());
        when(accessControl.scope(AssessmentAccessService.INVIGILATOR_PERMISSION)).thenReturn(scope);
        when(accessControl.isVisibleCandidate(candidate, scope)).thenReturn(true);
        when(candidateRepository.findDetailedBySessionId(sessionId)).thenReturn(java.util.List.of(candidate));
        var checkIn = AssessmentCandidateCheckIn.builder()
                .candidate(candidate)
                .checkedInBy(actor)
                .verificationMethod(AssessmentCheckInVerificationMethod.MANUAL_EXCEPTION)
                .manualReason("Card unavailable")
                .checkedInAt(java.time.OffsetDateTime.now())
                .build();
        checkIn.setCandidateId(candidateId);
        when(checkInRepository.findAllById(java.util.List.of(candidateId))).thenReturn(java.util.List.of(checkIn));

        var statuses = service.listCheckInStatuses(assessmentId, sessionId);

        assertThat(statuses).hasSize(1);
        assertThat(statuses.getFirst().verificationStatus()).isEqualTo("CHECKED_IN");
        assertThat(statuses.getFirst().verificationMethod()).isEqualTo("MANUAL_EXCEPTION");
        assertThat(statuses.getFirst().assessmentTaken()).isFalse();
    }

    @Test
    void statusListMovesCandidatesFromCheckInToSubmittedUsingLatestAttempt() {
        allowEligibleSession();
        var scope = new AssessmentAccessService.SectionScope(true, Set.of());
        when(accessControl.scope(AssessmentAccessService.INVIGILATOR_PERMISSION)).thenReturn(scope);
        when(accessControl.isVisibleCandidate(any(), org.mockito.ArgumentMatchers.eq(scope)))
                .thenReturn(true);
        AssessmentCandidate candidateTwo = scheduledCandidate("ADM-2");
        AssessmentCandidate candidateThree = scheduledCandidate("ADM-3");
        when(candidateRepository.findDetailedBySessionId(sessionId))
                .thenReturn(java.util.List.of(candidate, candidateTwo, candidateThree));
        var checkIn = AssessmentCandidateCheckIn.builder()
                .candidate(candidate)
                .checkedInBy(actor)
                .verificationMethod(AssessmentCheckInVerificationMethod.MANUAL_EXCEPTION)
                .checkedInAt(java.time.OffsetDateTime.now())
                .build();
        checkIn.setCandidateId(candidateId);
        when(checkInRepository.findAllById(
                java.util.List.of(candidateId, candidateTwo.getId(), candidateThree.getId())))
                .thenReturn(java.util.List.of(checkIn));

        AssessmentAttempt latestInProgress = attempt(candidate, 2, AssessmentAttemptStatus.IN_PROGRESS);
        AssessmentAttempt previousSubmission = attempt(candidate, 1, AssessmentAttemptStatus.SUBMITTED);
        AssessmentAttempt submitted = attempt(candidateTwo, 1, AssessmentAttemptStatus.AUTO_SUBMITTED);
        when(attemptRepository.findBySessionIdAndCandidateIdInOrderByAttemptNumberDesc(
                sessionId, java.util.List.of(candidateId, candidateTwo.getId(), candidateThree.getId())))
                .thenReturn(java.util.List.of(latestInProgress, previousSubmission, submitted));

        var statuses = service.listCheckInStatuses(assessmentId, sessionId);

        assertThat(statuses).hasSize(3);
        assertThat(statuses.get(0).verificationStatus()).isEqualTo("CHECKED_IN");
        assertThat(statuses.get(0).assessmentTaken()).isFalse();
        assertThat(statuses.get(1).verificationStatus()).isEqualTo("NOT_CHECKED_IN");
        assertThat(statuses.get(1).assessmentTaken()).isTrue();
        assertThat(statuses.get(2).verificationStatus()).isEqualTo("NOT_CHECKED_IN");
        assertThat(statuses.get(2).assessmentTaken()).isFalse();
    }

    private AssessmentCandidate scheduledCandidate(String admissionNumber) {
        StudentProfile profile = new StudentProfile();
        profile.setId(UUID.randomUUID());
        profile.setAdmissionNumber(admissionNumber);
        profile.setFirstName("Candidate");
        profile.setLastName(admissionNumber);
        return AssessmentCandidate.builder()
                .id(UUID.randomUUID())
                .studentProfile(profile)
                .included(true)
                .build();
    }

    private AssessmentAttempt attempt(
            AssessmentCandidate candidate, int number, AssessmentAttemptStatus status) {
        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setCandidate(candidate);
        attempt.setAttemptNumber(number);
        attempt.setStatus(status);
        return attempt;
    }

    private void allowEligibleSession() {
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = new Branch();
        branch.setId(branchId);
        branch.setTimezone("UTC");
        Assessment assessment = new Assessment();
        assessment.setId(assessmentId);
        assessment.setOrganization(organization);
        assessment.setBranch(branch);
        assessment.setIsActive(true);
        AssessmentVersion version = new AssessmentVersion();
        version.setAssessment(assessment);
        version.setStatus(AssessmentVersionStatus.PUBLISHED);
        AssessmentSession session = new AssessmentSession();
        session.setId(sessionId);
        session.setVersion(version);
        session.setStatus(AssessmentSessionStatus.SCHEDULED);
        session.setAssessmentDate(LocalDate.now(ZoneOffset.UTC));
        session.setStartTime(LocalTime.now(ZoneOffset.UTC).minusMinutes(1));
        session.setEndTime(session.getStartTime().plusHours(1));
        when(sessionRepository.findDetailedById(sessionId)).thenReturn(Optional.of(session));
        when(invigilatorAccess.requireAssignedSession(assessmentId, sessionId, actor))
                .thenReturn(session);
        when(accessControl.scope(AssessmentAccessService.INVIGILATOR_PERMISSION))
                .thenReturn(new AssessmentAccessService.SectionScope(true, Set.of()));
    }

    private void allowAssignedInvigilatorAndValidCard() {
        when(invigilatorRepository.findBySessionIdAndUserId(sessionId, actorId))
                .thenReturn(Optional.of(new AssessmentInvigilator()));
        when(studentIdCardService.verifyActiveCardToken(cardToken, organizationId, branchId))
                .thenReturn(new StudentIdCardService.VerifiedStudentCard(student, 3));
        when(candidateRepository.findForCheckIn(sessionId, studentId)).thenReturn(Optional.of(candidate));
    }
}
