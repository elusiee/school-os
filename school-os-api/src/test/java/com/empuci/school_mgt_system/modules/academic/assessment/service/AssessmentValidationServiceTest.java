package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentType;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.CandidateSource;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.InvigilatorRole;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionClassRepository;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentAggregationPolicy;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentDeliveryMode;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ScheduleValidationResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ValidationIssueResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleValidationException;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.Venue;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.VenueType;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableEntryRepository;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableEntry;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetablePeriod;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssessmentValidationServiceTest {

    private final AssessmentCandidateRepository candidateRepository =
            mock(AssessmentCandidateRepository.class);
    private final AssessmentInvigilatorRepository invigilatorRepository =
            mock(AssessmentInvigilatorRepository.class);
    private final AssessmentSessionRepository sessionRepository =
            mock(AssessmentSessionRepository.class);
    private final AssessmentSessionClassRepository sessionClassRepository =
            mock(AssessmentSessionClassRepository.class);
    private final AssessmentConfigRepository configRepository =
            mock(AssessmentConfigRepository.class);
    private final ClassSectionSubjectRepository assignmentRepository =
            mock(ClassSectionSubjectRepository.class);
    private final TimetableEntryRepository timetableEntryRepository =
            mock(TimetableEntryRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final AssessmentValidationService service = new AssessmentValidationService(
            candidateRepository, invigilatorRepository, sessionRepository, sessionClassRepository,
            configRepository, assignmentRepository, timetableEntryRepository, userRepository);

    private Organization organization;
    private Branch branch;
    private Subject subject;
    private ClassSection sectionA;
    private ClassSection sectionB;
    private Assessment assessment;
    private AssessmentVersion version;
    private Venue venue;
    private User invigilator;

    @BeforeEach
    void setUp() {
        organization = Organization.builder().id(UUID.randomUUID()).name("School").slug("school").build();
        branch = Branch.builder().id(UUID.randomUUID()).name("Main").organization(organization).build();
        subject = Subject.builder().id(UUID.randomUUID()).name("Maths").code("MTH")
                .organization(organization).isActive(true).build();
        sectionA = section("A");
        sectionB = section("B");
        assessment = Assessment.builder().id(UUID.randomUUID()).organization(organization)
                .branch(branch).name("Finals").assessmentType(AssessmentType.FINAL_EXAMINATION)
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2026, 11, 25)).isActive(true).build();
        version = AssessmentVersion.builder().id(UUID.randomUUID())
                .assessment(assessment).versionNumber(1).build();
        venue = Venue.builder().id(UUID.randomUUID()).organization(organization).branch(branch)
                .name("Hall").venueType(VenueType.EXAMINATION_HALL).capacity(10).isExamVenue(true)
                .isActive(true).build();
        invigilator = User.builder().id(UUID.randomUUID()).organization(organization)
                .firstName("Ivy").lastName("Invigilator").email("ivy@school.test").isActive(true).build();

        when(assignmentRepository.existsByClassSectionIdAndSubjectId(any(), any())).thenReturn(true);
        when(sessionRepository.findPublishedForBranchBetweenExcludingAssessment(
                any(), any(), any(), any())).thenReturn(List.of());
        when(candidateRepository.findPublishedForBranchBetweenExcludingAssessment(
                any(), any(), any(), any())).thenReturn(List.of());
        when(invigilatorRepository.findByVersionId(any())).thenReturn(List.of());
        when(candidateRepository.findByVersionId(any())).thenReturn(List.of());
        when(userRepository.existsStaffAssignmentInBranch(
                invigilator.getId(), organization.getId(), branch.getId())).thenReturn(true);
    }

    @Test
    void sessionOutsideAssessmentDatesIsRejected() {
        AssessmentSession session = session(sectionA, LocalDate.of(2026, 12, 1),
                "09:00", "11:00", null);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(session));

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("SESSION_OUTSIDE_DATE_RANGE");
    }

    @Test
    void endTimeMustBeAfterStartTime() {
        AssessmentSession session = session(sectionA, LocalDate.of(2026, 11, 21),
                "11:00", "09:00", null);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(session));

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("INVALID_SESSION_TIME");
    }

    @Test
    void cancelledSessionDoesNotCreateClassOrVenueConflicts() {
        LocalDate date = LocalDate.of(2026, 11, 21);
        AssessmentSession cancelled = session(sectionA, date, "09:00", "11:00", venue);
        cancelled.setStatus(AssessmentSessionStatus.CANCELLED);
        AssessmentSession active = session(sectionA, date, "09:30", "10:30", venue);
        when(sessionRepository.findDetailedByVersionId(version.getId()))
                .thenReturn(List.of(cancelled, active));

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.errors()).extracting(issue -> issue.code())
                .doesNotContain("CLASS_SESSION_OVERLAP", "VENUE_SESSION_OVERLAP");
    }

    @Test
    void publicationValidationRequiresAtLeastOneInvigilator() {
        AcademicSession academicSession = AcademicSession.builder()
                .id(UUID.randomUUID()).name("2026/2027").build();
        assessment.setAcademicSession(academicSession);
        sectionA.setAcademicSession(academicSession);
        AssessmentSession session = session(sectionA, LocalDate.of(2026, 11, 21),
                "09:00", "11:00", null);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(session));

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.errors()).extracting(ValidationIssueResponse::code)
                .contains("NO_INVIGILATOR");
        assertThat(service.validateDraft(assessment, version).errors())
                .extracting(ValidationIssueResponse::code)
                .doesNotContain("NO_INVIGILATOR");
        assertThatThrownBy(() -> service.assertValid(assessment, version))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessage("The assessment schedule contains conflicts.");
        service.assertDraftValid(assessment, version);
    }

    @Test
    void inactiveOrArchivedCandidateIsRejected() {
        AssessmentSession session = session(sectionA, LocalDate.of(2026, 11, 21),
                "09:00", "11:00", null);
        StudentProfile inactive = student("Inactive");
        inactive.setEnrollmentStatus(EnrollmentStatus.SUSPENDED);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(session));
        when(candidateRepository.findByVersionId(version.getId()))
                .thenReturn(List.of(candidate(session, inactive)));

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.errors()).extracting(ValidationIssueResponse::code)
                .contains("CANDIDATE_INELIGIBLE");
    }

    @Test
    void candidateMustBelongToTheAssessmentAcademicSession() {
        AcademicSession assessmentSession = AcademicSession.builder().id(UUID.randomUUID()).name("2026").build();
        AcademicSession otherSession = AcademicSession.builder().id(UUID.randomUUID()).name("2025").build();
        assessment.setAcademicSession(assessmentSession);
        sectionA.setAcademicSession(otherSession);
        StudentProfile student = student("WrongSession");
        student.getCurrentClassSection().setAcademicSession(otherSession);
        AssessmentSession session = session(sectionA, LocalDate.of(2026, 11, 21),
                "09:00", "11:00", null);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(session));
        when(candidateRepository.findByVersionId(version.getId()))
                .thenReturn(List.of(candidate(session, student)));

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.errors()).extracting(ValidationIssueResponse::code)
                .contains("CANDIDATE_ACADEMIC_SESSION");
    }

    @Test
    void candidatesCannotExceedVenueCapacity() {
        AssessmentSession session = session(sectionA, LocalDate.of(2026, 11, 21),
                "09:00", "11:00", venue);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(session));
        List<AssessmentCandidate> candidates = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            candidates.add(candidate(session, student("Student" + i)));
        }
        when(candidateRepository.findByVersionId(version.getId())).thenReturn(candidates);

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("VENUE_CAPACITY_EXCEEDED");
    }

    @Test
    void legacyUnmappedSessionClassRemainsPaperDelivery() {
        AssessmentSession session = session(sectionA, LocalDate.of(2026, 11, 21),
                "09:00", "11:00", null);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(session));

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.errors()).extracting(ValidationIssueResponse::code)
                .doesNotContain("ASSESSMENT_COMPONENT_MAPPING_REQUIRED",
                        "ASSESSMENT_COMPONENT_SCOPE_MISMATCH");
    }

    @Test
    void mappedCbtComponentMustMatchExactSessionAndSectionScope() {
        AcademicSession academicSession = AcademicSession.builder().id(UUID.randomUUID())
                .name("2026/2027").build();
        Term term = Term.builder().id(UUID.randomUUID()).name("First Term")
                .academicSession(academicSession).build();
        Classes grade = Classes.builder().id(UUID.randomUUID()).name("Grade 1").build();
        assessment.setAcademicSession(academicSession);
        assessment.setTerm(term);
        sectionA.setAcademicSession(academicSession);
        sectionA.setClasses(grade);
        AssessmentConfig config = AssessmentConfig.builder().id(UUID.randomUUID())
                .organization(organization).branch(branch).academicSession(academicSession)
                .term(term).subject(subject).classes(grade).isLocked(true)
                .deliveryMode(AssessmentDeliveryMode.CBT)
                .aggregationPolicy(AssessmentAggregationPolicy.SINGLE).build();
        AssessmentSession session = session(sectionA, LocalDate.of(2026, 11, 21),
                "09:00", "11:00", null);
        session.getClassSections().iterator().next().setAssessmentConfig(config);
        session.getClassSections().iterator().next()
                .setDeliveryModeSnapshot(AssessmentDeliveryMode.CBT);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(session));
        when(configRepository.findForUpdateById(config.getId())).thenReturn(java.util.Optional.of(config));
        when(sessionClassRepository.countOtherAssessmentsForConfig(config.getId(), assessment.getId()))
                .thenReturn(0L);

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.errors()).extracting(ValidationIssueResponse::code)
                .doesNotContain("ASSESSMENT_COMPONENT_SCOPE_MISMATCH",
                        "ASSESSMENT_COMPONENT_UNLOCKED",
                        "ASSESSMENT_COMPONENT_CONFIGURATION_CHANGED",
                        "CBT_COMPONENT_MULTIPLE_ACTIVITIES");
    }

    @Test
    void publishedSINGLEComponentRejectsMappingFromAnotherAssessmentActivity() {
        AcademicSession academicSession = AcademicSession.builder().id(UUID.randomUUID())
                .name("2026/2027").build();
        Term term = Term.builder().id(UUID.randomUUID()).name("First Term")
                .academicSession(academicSession).build();
        Classes grade = Classes.builder().id(UUID.randomUUID()).name("Grade 1").build();
        assessment.setAcademicSession(academicSession);
        assessment.setTerm(term);
        sectionA.setAcademicSession(academicSession);
        sectionA.setClasses(grade);
        AssessmentConfig config = AssessmentConfig.builder().id(UUID.randomUUID())
                .organization(organization).branch(branch).academicSession(academicSession)
                .term(term).subject(subject).classes(grade).isLocked(true)
                .deliveryMode(AssessmentDeliveryMode.CBT)
                .aggregationPolicy(AssessmentAggregationPolicy.SINGLE).build();
        AssessmentSession session = session(sectionA, LocalDate.of(2026, 11, 21),
                "09:00", "11:00", null);
        AssessmentSessionClass mapping = session.getClassSections().iterator().next();
        mapping.setAssessmentConfig(config);
        mapping.setDeliveryModeSnapshot(AssessmentDeliveryMode.CBT);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(session));
        when(configRepository.findForUpdateById(config.getId())).thenReturn(java.util.Optional.of(config));
        when(sessionClassRepository.countOtherAssessmentsForConfig(config.getId(), assessment.getId()))
                .thenReturn(1L);

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.errors()).extracting(ValidationIssueResponse::code)
                .contains("CBT_COMPONENT_MULTIPLE_ACTIVITIES");
    }

    @Test
    void changedComponentDeliveryRequiresDraftMappingRefreshBeforePublication() {
        AcademicSession academicSession = AcademicSession.builder().id(UUID.randomUUID())
                .name("2026/2027").build();
        Term term = Term.builder().id(UUID.randomUUID()).name("First Term")
                .academicSession(academicSession).build();
        Classes grade = Classes.builder().id(UUID.randomUUID()).name("Grade 1").build();
        assessment.setAcademicSession(academicSession);
        assessment.setTerm(term);
        sectionA.setAcademicSession(academicSession);
        sectionA.setClasses(grade);
        AssessmentConfig config = AssessmentConfig.builder().id(UUID.randomUUID())
                .organization(organization).branch(branch).academicSession(academicSession)
                .term(term).subject(subject).classes(grade).isLocked(true)
                .deliveryMode(AssessmentDeliveryMode.CBT)
                .aggregationPolicy(AssessmentAggregationPolicy.SINGLE).build();
        AssessmentSession session = session(sectionA, LocalDate.of(2026, 11, 21),
                "09:00", "11:00", null);
        AssessmentSessionClass mapping = session.getClassSections().iterator().next();
        mapping.setAssessmentConfig(config);
        mapping.setDeliveryModeSnapshot(AssessmentDeliveryMode.PAPER);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(session));
        when(configRepository.findForUpdateById(config.getId())).thenReturn(java.util.Optional.of(config));
        when(sessionClassRepository.countOtherAssessmentsForConfig(config.getId(), assessment.getId()))
                .thenReturn(0L);

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.errors()).extracting(ValidationIssueResponse::code)
                .contains("ASSESSMENT_COMPONENT_CONFIGURATION_CHANGED");
    }

    @Test
    void venueCannotHostOverlappingSessions() {
        AssessmentSession published = session(sectionB, LocalDate.of(2026, 11, 21),
                "09:00", "11:00", venue);
        AssessmentSession draft = session(sectionA, LocalDate.of(2026, 11, 21),
                "10:00", "12:00", venue);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(draft));
        when(sessionRepository.findPublishedForBranchBetweenExcludingAssessment(
                eq(branch.getId()), any(), any(), eq(assessment.getId())))
                .thenReturn(List.of(published));

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("VENUE_SESSION_OVERLAP");
    }

    @Test
    void classSectionConflictIdentifiesExistingAssessmentAndSchedule() {
        AssessmentSession draft = session(sectionA, LocalDate.of(2026, 11, 21),
                "10:00", "11:00", null);
        AssessmentSession existing = session(sectionA, LocalDate.of(2026, 11, 21),
                "09:30", "10:30", null);
        existing.setVersion(publishedVersion("Mathematics Test"));
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(draft));
        when(sessionRepository.findPublishedForBranchBetweenExcludingAssessment(
                eq(branch.getId()), any(), any(), eq(assessment.getId())))
                .thenReturn(List.of(existing));

        ScheduleValidationResponse result = service.validate(assessment, version);

        var issue = result.errors().stream()
                .filter(value -> "CLASS_SESSION_OVERLAP".equals(value.code()))
                .findFirst().orElseThrow();
        assertThat(issue.conflictDetails().resourceType()).isEqualTo("CLASS_SECTION");
        assertThat(issue.conflictDetails().resourceName()).isEqualTo("A");
        assertThat(issue.conflictDetails().sessions())
                .anySatisfy(conflict -> {
                    assertThat(conflict.sessionId()).isEqualTo(existing.getId());
                    assertThat(conflict.assessmentName()).isEqualTo("Mathematics Test");
                    assertThat(conflict.subjectName()).isEqualTo("Maths");
                    assertThat(conflict.assessmentDate()).isEqualTo(LocalDate.of(2026, 11, 21));
                    assertThat(conflict.startTime()).isEqualTo(LocalTime.parse("09:30"));
                    assertThat(conflict.endTime()).isEqualTo(LocalTime.parse("10:30"));
                    assertThat(conflict.classSections()).containsExactly("A");
                });
    }

    @Test
    void roomConflictIdentifiesOccupiedVenueAndAssessment() {
        AssessmentSession draft = session(sectionA, LocalDate.of(2026, 11, 21),
                "10:00", "11:00", venue);
        AssessmentSession existing = session(sectionB, LocalDate.of(2026, 11, 21),
                "09:30", "10:30", venue);
        existing.setVersion(publishedVersion("English Examination"));
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(draft));
        when(sessionRepository.findPublishedForBranchBetweenExcludingAssessment(
                eq(branch.getId()), any(), any(), eq(assessment.getId())))
                .thenReturn(List.of(existing));

        ScheduleValidationResponse result = service.validate(assessment, version);

        var issue = result.errors().stream()
                .filter(value -> "VENUE_SESSION_OVERLAP".equals(value.code()))
                .findFirst().orElseThrow();
        assertThat(issue.conflictDetails().resourceType()).isEqualTo("VENUE");
        assertThat(issue.conflictDetails().resourceName()).isEqualTo("Hall");
        assertThat(issue.conflictDetails().sessions())
                .anySatisfy(conflict -> {
                    assertThat(conflict.sessionId()).isEqualTo(existing.getId());
                    assertThat(conflict.assessmentName()).isEqualTo("English Examination");
                    assertThat(conflict.venueName()).isEqualTo("Hall");
                });
    }

    @Test
    void invigilatorCannotSuperviseOverlappingSessions() {
        AssessmentSession first = session(sectionA, LocalDate.of(2026, 11, 21),
                "09:00", "11:00", null);
        AssessmentSession second = session(sectionB, LocalDate.of(2026, 11, 21),
                "10:00", "12:00", null);
        when(sessionRepository.findDetailedByVersionId(version.getId()))
                .thenReturn(List.of(first, second));
        when(invigilatorRepository.findByVersionId(version.getId())).thenReturn(List.of(
                invigilator(first), invigilator(second)));

        ScheduleValidationResponse result = service.validate(assessment, version);

        var issue = result.errors().stream()
                .filter(value -> "INVIGILATOR_SESSION_OVERLAP".equals(value.code()))
                .findFirst().orElseThrow();
        assertThat(issue.conflictDetails().resourceType()).isEqualTo("INVIGILATOR");
        assertThat(issue.conflictDetails().resourceName()).isEqualTo("Ivy Invigilator");
        assertThat(issue.conflictDetails().sessions()).hasSize(2);
    }

    @Test
    void invigilatorTeachingConflictIdentifiesPublishedTimetableLesson() {
        LocalDate date = LocalDate.of(2026, 11, 21);
        AssessmentSession session = session(sectionA, date, "09:00", "11:00", null);
        TimetablePeriod starts = TimetablePeriod.builder().id(UUID.randomUUID())
                .name("Period 1").sequence(1).startTime(LocalTime.parse("09:30"))
                .endTime(LocalTime.parse("10:00")).build();
        TimetablePeriod ends = TimetablePeriod.builder().id(UUID.randomUUID())
                .name("Period 2").sequence(2).startTime(LocalTime.parse("10:00"))
                .endTime(LocalTime.parse("10:30")).build();
        TimetableEntry lesson = TimetableEntry.builder().id(UUID.randomUUID())
                .classSection(sectionB).subject(subject).teacher(invigilator).venue(venue)
                .dayOfWeek(date.getDayOfWeek()).startPeriod(starts).endPeriod(ends).build();
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(session));
        when(invigilatorRepository.findByVersionId(version.getId()))
                .thenReturn(List.of(invigilator(session)));
        when(timetableEntryRepository.findPublishedByTeacherAndDay(
                branch.getId(), invigilator.getId(), date.getDayOfWeek()))
                .thenReturn(List.of(lesson));

        ScheduleValidationResponse result = service.validate(assessment, version);

        var issue = result.errors().stream()
                .filter(value -> "INVIGILATOR_TEACHING_CONFLICT".equals(value.code()))
                .findFirst().orElseThrow();
        assertThat(issue.conflictDetails().resourceType()).isEqualTo("TIMETABLE_LESSON");
        assertThat(issue.conflictDetails().resourceName()).isEqualTo("Ivy Invigilator");
        assertThat(issue.conflictDetails().relatedSchedules()).singleElement()
                .satisfies(schedule -> {
                    assertThat(schedule.scheduleId()).isEqualTo(lesson.getId());
                    assertThat(schedule.name()).isEqualTo("Published timetable lesson");
                    assertThat(schedule.subjectName()).isEqualTo("Maths");
                    assertThat(schedule.date()).isEqualTo(date);
                    assertThat(schedule.startTime()).isEqualTo(LocalTime.parse("09:30"));
                    assertThat(schedule.endTime()).isEqualTo(LocalTime.parse("10:30"));
                    assertThat(schedule.classSections()).containsExactly("B");
                    assertThat(schedule.venueName()).isEqualTo("Hall");
                });
    }

    @Test
    void overlappingCandidatesAreCountedWithoutExposingStudentDetails() {
        AssessmentSession draft = session(sectionA, LocalDate.of(2026, 11, 21),
                "10:00", "11:00", null);
        AssessmentSession existing = session(sectionB, LocalDate.of(2026, 11, 21),
                "09:30", "10:30", null);
        existing.setVersion(publishedVersion("Science Examination"));
        StudentProfile sharedCandidate = student("PrivateStudentName");
        StudentProfile secondSharedCandidate = student("AnotherPrivateStudentName");
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(draft));
        when(sessionRepository.findPublishedForBranchBetweenExcludingAssessment(
                eq(branch.getId()), any(), any(), eq(assessment.getId())))
                .thenReturn(List.of(existing));
        when(candidateRepository.findByVersionId(version.getId()))
                .thenReturn(List.of(candidate(draft, sharedCandidate),
                        candidate(draft, secondSharedCandidate)));
        when(candidateRepository.findPublishedForBranchBetweenExcludingAssessment(
                eq(branch.getId()), any(), any(), eq(assessment.getId())))
                .thenReturn(List.of(candidate(existing, sharedCandidate),
                        candidate(existing, secondSharedCandidate)));

        ScheduleValidationResponse result = service.validate(assessment, version);

        var issue = result.errors().stream()
                .filter(value -> "STUDENT_SESSION_OVERLAP".equals(value.code()))
                .findFirst().orElseThrow();
        assertThat(issue.conflictDetails().resourceType()).isEqualTo("CANDIDATE");
        assertThat(issue.conflictDetails().overlappingCandidateCount()).isEqualTo(2);
        assertThat(issue.conflictDetails().sessions())
                .anySatisfy(conflict -> assertThat(conflict.assessmentName())
                        .isEqualTo("Science Examination"));
        assertThat(issue.conflictDetails().toString())
                .doesNotContain("PrivateStudentName", "AnotherPrivateStudentName");
    }

    @Test
    void reportsSimultaneousClassAndVenueConflicts() {
        AssessmentSession draft = session(sectionA, LocalDate.of(2026, 11, 21),
                "10:00", "11:00", venue);
        AssessmentSession existing = session(sectionA, LocalDate.of(2026, 11, 21),
                "09:30", "10:30", venue);
        existing.setVersion(publishedVersion("Existing Assessment"));
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(draft));
        when(sessionRepository.findPublishedForBranchBetweenExcludingAssessment(
                eq(branch.getId()), any(), any(), eq(assessment.getId())))
                .thenReturn(List.of(existing));

        ScheduleValidationResponse result = service.validateDraft(assessment, version);

        assertThat(result.errors()).extracting(ValidationIssueResponse::code)
                .contains("CLASS_SESSION_OVERLAP", "VENUE_SESSION_OVERLAP");
        assertThat(result.errors()).extracting(ValidationIssueResponse::code)
                .doesNotContain("NO_INVIGILATOR");
        assertThat(result.errors().stream()
                .filter(issue -> issue.conflictDetails() != null)).hasSize(2);
        assertThatThrownBy(() -> service.assertDraftValid(assessment, version))
                .isInstanceOf(ScheduleValidationException.class)
                .satisfies(error -> assertThat(((ScheduleValidationException) error).getIssues())
                        .extracting(ValidationIssueResponse::code)
                        .contains("CLASS_SESSION_OVERLAP", "VENUE_SESSION_OVERLAP")
                        .doesNotContain("NO_INVIGILATOR"));
    }

    @Test
    void conflictFreeSessionPassesScheduleValidation() {
        AcademicSession academicSession = AcademicSession.builder()
                .id(UUID.randomUUID()).name("2026/2027").build();
        assessment.setAcademicSession(academicSession);
        sectionA.setAcademicSession(academicSession);
        AssessmentSession session = session(sectionA, LocalDate.of(2026, 11, 21),
                "09:00", "10:00", null);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(session));
        when(invigilatorRepository.findByVersionId(version.getId()))
                .thenReturn(List.of(invigilator(session)));

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.valid()).isTrue();
        assertThat(result.errors()).isEmpty();
        service.assertValid(assessment, version);
    }

    @Test
    void draftValidationExcludesPublishedVersionsOfTheAssessmentBeingEdited() {
        AssessmentSession draft = session(sectionA, LocalDate.of(2026, 11, 21),
                "10:00", "11:00", venue);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(draft));

        ScheduleValidationResponse result = service.validateDraft(assessment, version);

        assertThat(result.errors()).extracting(ValidationIssueResponse::code)
                .doesNotContain("CLASS_SESSION_OVERLAP", "VENUE_SESSION_OVERLAP",
                        "INVIGILATOR_SESSION_OVERLAP", "STUDENT_SESSION_OVERLAP");
        verify(sessionRepository).findPublishedForBranchBetweenExcludingAssessment(
                eq(branch.getId()), any(), any(), eq(assessment.getId()));
        verify(candidateRepository).findPublishedForBranchBetweenExcludingAssessment(
                eq(branch.getId()), any(), any(), eq(assessment.getId()));
    }

    private AssessmentVersion publishedVersion(String assessmentName) {
        Assessment publishedAssessment = Assessment.builder().id(UUID.randomUUID())
                .organization(organization).branch(branch).name(assessmentName)
                .assessmentType(AssessmentType.FINAL_EXAMINATION)
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2026, 11, 25)).isActive(true).build();
        return AssessmentVersion.builder().id(UUID.randomUUID())
                .assessment(publishedAssessment).versionNumber(1)
                .status(AssessmentVersionStatus.PUBLISHED).build();
    }

    private AssessmentSession session(ClassSection section, LocalDate date, String start,
                                      String end, Venue room) {
        AssessmentSession session = AssessmentSession.builder().id(UUID.randomUUID())
                .version(version).subject(subject).assessmentDate(date)
                .startTime(LocalTime.parse(start)).endTime(LocalTime.parse(end))
                .venue(room).build();
        session.setClassSections(new LinkedHashSet<>(List.of(
                AssessmentSessionClass.builder().id(UUID.randomUUID()).session(session)
                        .classSection(section).build())));
        return session;
    }

    private AssessmentInvigilator invigilator(AssessmentSession session) {
        return AssessmentInvigilator.builder().id(UUID.randomUUID()).session(session)
                .user(invigilator).invigilatorRole(InvigilatorRole.INVIGILATOR).build();
    }

    private AssessmentCandidate candidate(AssessmentSession session, StudentProfile student) {
        return AssessmentCandidate.builder().id(UUID.randomUUID()).session(session)
                .studentProfile(student).source(CandidateSource.CLASS_DERIVED).included(true).build();
    }

    private StudentProfile student(String firstName) {
        return StudentProfile.builder().id(UUID.randomUUID()).organization(organization)
                .branch(branch).currentClassSection(sectionA).firstName(firstName)
                .lastName("Learner").admissionNumber(firstName).enrollmentStatus(EnrollmentStatus.ACTIVE)
                .build();
    }

    private ClassSection section(String name) {
        return ClassSection.builder().id(UUID.randomUUID()).branch(branch)
                .organization(organization).name(name).isActive(true).build();
    }
}
