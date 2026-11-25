package com.empuci.school_mgt_system.modules.assignment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.assignment.dto.request.RecordCompletionRequest;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentRosterEntryResponse;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentStatsResponse;
import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentRecipient;
import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTracking;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentStatus;
import com.empuci.school_mgt_system.modules.assignment.enums.TrackingStatus;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentRecipientRepository;
import com.empuci.school_mgt_system.modules.assignment.repository.AssignmentTrackingRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssignmentTrackingServiceTest {

    @Mock private AssignmentAccessService access;
    @Mock private AssignmentRecipientRepository recipients;
    @Mock private AssignmentTrackingRepository tracking;
    @Mock private StudentProfileRepository students;
    @Mock private UserRepository users;
    @Mock private AuditService audit;

    @InjectMocks private AssignmentTrackingService service;

    private UUID orgId;
    private UUID actorId;
    private Organization organization;
    private Branch branch;
    private ClassSection section;
    private StudentProfile student;
    private User actor;
    private Assignment assignment;

    @BeforeEach
    void setUp() {
        orgId = UUID.randomUUID();
        actorId = UUID.randomUUID();
        organization = AssignmentTestFixtures.organization();
        organization.setId(orgId);
        branch = AssignmentTestFixtures.branch(organization, UUID.randomUUID(), "Main");
        section = AssignmentTestFixtures.section(UUID.randomUUID(), organization, branch, "A");
        student = AssignmentTestFixtures.student(UUID.randomUUID(), organization, branch,
                section, "Ada", "Lovelace");
        actor = AssignmentTestFixtures.user(actorId, organization, "Tea", "Cher", "teacher@school.test");
        assignment = AssignmentTestFixtures.assignment(UUID.randomUUID(), organization, branch,
                AssignmentTestFixtures.academicSession(UUID.randomUUID()), actor,
                AssignmentAudience.CLASS_SECTION, new BigDecimal("20"));
        assignment.setStatus(AssignmentStatus.PUBLISHED);

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(actorId, orgId, "teacher@school.test"), null, List.of()));

        lenient().when(access.requireAssignment(assignment.getId(), "ASSIGNMENT_TRACK")).thenReturn(assignment);
        lenient().when(access.orgId()).thenReturn(orgId);
        lenient().when(access.userId()).thenReturn(actorId);
        lenient().when(access.actor()).thenReturn(actor);
        lenient().when(access.hasPermission("ASSIGNMENT_TRACK")).thenReturn(true);
        lenient().when(access.isUnrestricted(anyString())).thenReturn(true);
        lenient().when(access.canAccessStudent(anyString(), any(), any())).thenReturn(true);
        lenient().when(access.hasPermission("ASSIGNMENT_SCORE")).thenReturn(true);
        lenient().when(access.notFound(anyString())).thenAnswer(invocation ->
                new ResourceNotFoundException(invocation.getArgument(0)));
        lenient().when(students.findById(student.getId())).thenReturn(Optional.of(student));
        lenient().when(users.findById(actorId)).thenReturn(Optional.of(actor));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void markSubmittedStoresStatusScoreFeedbackAndRecorder() {
        when(recipients.existsByAssignmentIdAndStudentProfileId(assignment.getId(), student.getId()))
                .thenReturn(true);

        AssignmentRosterEntryResponse response = service.record(assignment.getId(), student.getId(),
                new RecordCompletionRequest(TrackingStatus.SUBMITTED, new BigDecimal("15"), "Good work"));

        ArgumentCaptor<AssignmentTracking> saved = ArgumentCaptor.forClass(AssignmentTracking.class);
        verify(tracking).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(TrackingStatus.SUBMITTED);
        assertThat(saved.getValue().getAwardedScore()).isEqualByComparingTo("15");
        assertThat(saved.getValue().getFeedback()).isEqualTo("Good work");
        assertThat(saved.getValue().getRecordedBy()).isEqualTo(actorId);
        assertThat(saved.getValue().getRecordedAt()).isNotNull();
        assertThat(response.status()).isEqualTo("SUBMITTED");
        assertThat(response.awardedScore()).isEqualByComparingTo("15");
        assertThat(response.recordedByName()).isEqualTo("Tea Cher");
        verify(audit).record(eq(actor), eq("RECORD_ASSIGNMENT_STATUS"), eq("ASSIGNMENT"),
                eq(assignment.getId()), eq("Ada Lovelace marked SUBMITTED with 15 marks."));
    }

    @Test
    void reverseToPendingClearsScoreAndFeedback() {
        when(recipients.existsByAssignmentIdAndStudentProfileId(assignment.getId(), student.getId()))
                .thenReturn(true);
        AssignmentTracking existing = AssignmentTracking.builder()
                .assignment(assignment).studentProfile(student)
                .status(TrackingStatus.SUBMITTED)
                .awardedScore(new BigDecimal("18")).feedback("Excellent").build();
        when(tracking.findByAssignmentIdAndStudentProfileId(assignment.getId(), student.getId()))
                .thenReturn(Optional.of(existing));

        AssignmentRosterEntryResponse response = service.record(assignment.getId(), student.getId(),
                new RecordCompletionRequest(TrackingStatus.PENDING, null, null));

        assertThat(existing.getStatus()).isEqualTo(TrackingStatus.PENDING);
        assertThat(existing.getAwardedScore()).isNull();
        assertThat(existing.getFeedback()).isNull();
        assertThat(response.status()).isEqualTo("PENDING");
        verify(tracking).save(existing);
    }

    @Test
    void scoreCanBeRecordedWhileStatusStaysPending() {
        when(recipients.existsByAssignmentIdAndStudentProfileId(assignment.getId(), student.getId()))
                .thenReturn(true);

        AssignmentRosterEntryResponse response = service.record(assignment.getId(), student.getId(),
                new RecordCompletionRequest(TrackingStatus.PENDING, new BigDecimal("7"), null));

        ArgumentCaptor<AssignmentTracking> saved = ArgumentCaptor.forClass(AssignmentTracking.class);
        verify(tracking).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(TrackingStatus.PENDING);
        assertThat(saved.getValue().getAwardedScore()).isEqualByComparingTo("7");
        assertThat(response.awardedScore()).isEqualByComparingTo("7");
    }

    @Test
    void negativeAwardedScoreIsRejected() {
        assertThatThrownBy(() -> service.record(assignment.getId(), student.getId(),
                new RecordCompletionRequest(TrackingStatus.SUBMITTED, new BigDecimal("-1"), null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(tracking, never()).save(any());
        verify(audit, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void scoreAboveAllottedMarksIsRejected() {
        assertThatThrownBy(() -> service.record(assignment.getId(), student.getId(),
                new RecordCompletionRequest(TrackingStatus.SUBMITTED, new BigDecimal("20.01"), null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(tracking, never()).save(any());
    }

    @Test
    void scoreEqualAllottedMarksIsAccepted() {
        when(recipients.existsByAssignmentIdAndStudentProfileId(assignment.getId(), student.getId()))
                .thenReturn(true);

        service.record(assignment.getId(), student.getId(),
                new RecordCompletionRequest(TrackingStatus.SUBMITTED, new BigDecimal("20"), null));

        ArgumentCaptor<AssignmentTracking> saved = ArgumentCaptor.forClass(AssignmentTracking.class);
        verify(tracking).save(saved.capture());
        assertThat(saved.getValue().getAwardedScore()).isEqualByComparingTo("20");
    }

    @Test
    void scoreIsAllowedWhenAllottedMarksAreNull() {
        assignment.setAllottedMarks(null);
        when(recipients.existsByAssignmentIdAndStudentProfileId(assignment.getId(), student.getId()))
                .thenReturn(true);

        service.record(assignment.getId(), student.getId(),
                new RecordCompletionRequest(TrackingStatus.SUBMITTED, new BigDecimal("100"), null));

        ArgumentCaptor<AssignmentTracking> saved = ArgumentCaptor.forClass(AssignmentTracking.class);
        verify(tracking).save(saved.capture());
        assertThat(saved.getValue().getAwardedScore()).isEqualByComparingTo("100");
    }

    @Test
    void recordingScoreWithoutPermissionIsForbidden() {
        when(access.hasPermission("ASSIGNMENT_SCORE")).thenReturn(false);

        assertThatThrownBy(() -> service.record(assignment.getId(), student.getId(),
                new RecordCompletionRequest(TrackingStatus.SUBMITTED, new BigDecimal("5"), null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(tracking, never()).save(any());
    }

    @Test
    void scoreOnlyEditorCannotChangeCompletionStatus() {
        AssignmentTracking existing = AssignmentTracking.builder()
                .assignment(assignment).studentProfile(student).status(TrackingStatus.PENDING).build();
        when(tracking.findByAssignmentIdAndStudentProfileId(assignment.getId(), student.getId()))
                .thenReturn(Optional.of(existing));
        when(recipients.existsByAssignmentIdAndStudentProfileId(assignment.getId(), student.getId()))
                .thenReturn(true);
        when(access.hasPermission("ASSIGNMENT_TRACK")).thenReturn(false);
        when(access.hasPermission("ASSIGNMENT_SCORE")).thenReturn(true);

        assertThatThrownBy(() -> service.record(assignment.getId(), student.getId(),
                new RecordCompletionRequest(TrackingStatus.SUBMITTED, new BigDecimal("5"), null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(tracking, never()).save(any());
    }

    @Test
    void statusOnlyRecordingDoesNotRequireScoringPermission() {
        when(recipients.existsByAssignmentIdAndStudentProfileId(assignment.getId(), student.getId()))
                .thenReturn(true);

        service.record(assignment.getId(), student.getId(),
                new RecordCompletionRequest(TrackingStatus.SUBMITTED, null, null));

        verify(access, never()).hasPermission("ASSIGNMENT_SCORE");
        verify(tracking).save(any());
    }

    @Test
    void studentOutsideRosterCannotBeTracked() {
        StudentProfile intruder = AssignmentTestFixtures.student(UUID.randomUUID(), organization,
                null, null, "Not", "Eligible");
        when(recipients.existsByAssignmentIdAndStudentProfileId(assignment.getId(), intruder.getId()))
                .thenReturn(false);

        assertThatThrownBy(() -> service.record(assignment.getId(), intruder.getId(),
                new RecordCompletionRequest(TrackingStatus.SUBMITTED, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(tracking, never()).save(any());
    }

    @Test
    void statsCountSubmittedAndComputeRoundedPercentageAndAverage() {
        when(recipients.countByAssignmentIdAndIncludedTrue(assignment.getId())).thenReturn(10L);
        when(tracking.countByAssignmentIdAndStatus(assignment.getId(), TrackingStatus.SUBMITTED))
                .thenReturn(7L);
        when(tracking.averageAwardedScore(assignment.getId())).thenReturn(new BigDecimal("15.50"));

        AssignmentStatsResponse stats = service.stats(assignment.getId());

        assertThat(stats.total()).isEqualTo(10);
        assertThat(stats.submitted()).isEqualTo(7);
        assertThat(stats.pending()).isEqualTo(3);
        assertThat(stats.completionPercentage()).isEqualTo(70);
        assertThat(stats.averageAwardedScore()).isEqualByComparingTo("15.50");
    }

    @Test
    void statsWithNoRecipientsReportZeroPercent() {
        when(recipients.countByAssignmentIdAndIncludedTrue(assignment.getId())).thenReturn(0L);

        AssignmentStatsResponse stats = service.stats(assignment.getId());

        assertThat(stats.completionPercentage()).isZero();
        assertThat(stats.pending()).isZero();
    }

    @Test
    void rosterFiltersByStatusAndSearchAndSortsBySectionThenSurname() {
        ClassSection sectionB = AssignmentTestFixtures.section(UUID.randomUUID(), organization, branch, "B");
        StudentProfile zoe = AssignmentTestFixtures.student(UUID.randomUUID(), organization, branch,
                section, "Zoe", "Zulu");
        StudentProfile adam = AssignmentTestFixtures.student(UUID.randomUUID(), organization, branch,
                section, "Adam", "Alpha");
        StudentProfile mia = AssignmentTestFixtures.student(UUID.randomUUID(), organization, branch,
                sectionB, "Mia", "Mike");
        Map<UUID, StudentProfile> byId = List.of(zoe, adam, mia).stream()
                .collect(Collectors.toMap(StudentProfile::getId, Function.identity()));
        when(recipients.findByAssignmentIdAndIncludedTrue(assignment.getId())).thenReturn(List.of(
                recipient(zoe), recipient(adam), recipient(mia)));
        when(students.findById(any())).thenAnswer(invocation ->
                Optional.ofNullable(byId.get(invocation.getArgument(0))));
        when(tracking.findByAssignmentId(assignment.getId())).thenReturn(List.of(
                AssignmentTracking.builder().assignment(assignment).studentProfile(zoe)
                        .status(TrackingStatus.SUBMITTED).awardedScore(new BigDecimal("9"))
                        .recordedBy(actorId).build(),
                AssignmentTracking.builder().assignment(assignment).studentProfile(mia)
                        .status(TrackingStatus.PENDING).build()));

        Page<AssignmentRosterEntryResponse> all = service.roster(assignment.getId(), 0, 50, null, null);
        assertThat(all.getTotalElements()).isEqualTo(3);
        assertThat(all.getContent()).extracting(AssignmentRosterEntryResponse::lastName)
                .containsExactly("Alpha", "Zulu", "Mike");

        Page<AssignmentRosterEntryResponse> submitted = service.roster(assignment.getId(), 0, 50,
                TrackingStatus.SUBMITTED, null);
        assertThat(submitted.getContent()).extracting(AssignmentRosterEntryResponse::studentProfileId)
                .containsExactly(zoe.getId());
        assertThat(submitted.getContent().get(0).status()).isEqualTo("SUBMITTED");
        assertThat(submitted.getContent().get(0).recordedByName()).isEqualTo("Tea Cher");

        Page<AssignmentRosterEntryResponse> byName = service.roster(assignment.getId(), 0, 50, null, "adam");
        assertThat(byName.getContent()).extracting(AssignmentRosterEntryResponse::studentProfileId)
                .containsExactly(adam.getId());
        assertThat(byName.getContent().get(0).status()).isEqualTo("PENDING");

        Page<AssignmentRosterEntryResponse> byAdmission = service.roster(assignment.getId(), 0, 50,
                null, adam.getAdmissionNumber());
        assertThat(byAdmission.getContent()).extracting(AssignmentRosterEntryResponse::studentProfileId)
                .containsExactly(adam.getId());

        Page<AssignmentRosterEntryResponse> secondPage = service.roster(assignment.getId(), 1, 2, null, null);
        assertThat(secondPage.getContent()).extracting(AssignmentRosterEntryResponse::studentProfileId)
                .containsExactly(mia.getId());
    }

    @Test
    void scopedCallerCannotRecordAStudentOutsideTheirAssignedSections() {
        when(access.canAccessStudent(eq("ASSIGNMENT_TRACK"), eq(student.getId()), any())).thenReturn(false);
        when(recipients.existsByAssignmentIdAndStudentProfileId(assignment.getId(), student.getId()))
                .thenReturn(true);

        assertThatThrownBy(() -> service.record(assignment.getId(), student.getId(),
                new RecordCompletionRequest(TrackingStatus.SUBMITTED, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(tracking, never()).save(any());
    }

    @Test
    void scopedRosterAndStatsOnlyCountStudentsInsideTheCallersSections() {
        ClassSection anotherSection = AssignmentTestFixtures.section(UUID.randomUUID(), organization, branch, "B");
        StudentProfile outsider = AssignmentTestFixtures.student(UUID.randomUUID(), organization, branch,
                anotherSection, "Ben", "Other");
        Map<UUID, StudentProfile> byId = Map.of(student.getId(), student, outsider.getId(), outsider);
        when(access.isUnrestricted("ASSIGNMENT_TRACK")).thenReturn(false);
        when(access.canAccessStudent(eq("ASSIGNMENT_TRACK"), eq(student.getId()), any())).thenReturn(true);
        when(access.canAccessStudent(eq("ASSIGNMENT_TRACK"), eq(outsider.getId()), any())).thenReturn(false);
        when(recipients.findByAssignmentIdAndIncludedTrue(assignment.getId()))
                .thenReturn(List.of(recipient(student), recipient(outsider)));
        when(students.findById(any())).thenAnswer(invocation ->
                Optional.ofNullable(byId.get(invocation.getArgument(0))));
        when(tracking.findByAssignmentId(assignment.getId())).thenReturn(List.of(
                AssignmentTracking.builder().assignment(assignment).studentProfile(student)
                        .status(TrackingStatus.SUBMITTED).awardedScore(new BigDecimal("8")).build(),
                AssignmentTracking.builder().assignment(assignment).studentProfile(outsider)
                        .status(TrackingStatus.SUBMITTED).awardedScore(new BigDecimal("20")).build()));

        assertThat(service.roster(assignment.getId(), 0, 50, null, null).getTotalElements()).isEqualTo(1);
        AssignmentStatsResponse stats = service.stats(assignment.getId());
        assertThat(stats.total()).isEqualTo(1);
        assertThat(stats.submitted()).isEqualTo(1);
        assertThat(stats.averageAwardedScore()).isEqualByComparingTo("8.00");
    }

    private AssignmentRecipient recipient(StudentProfile profile) {
        return AssignmentRecipient.builder().assignment(assignment).studentProfile(profile).build();
    }
}
