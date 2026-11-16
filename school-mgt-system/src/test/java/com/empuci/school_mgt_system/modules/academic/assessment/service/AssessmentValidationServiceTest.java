package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentType;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.CandidateSource;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.InvigilatorRole;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ScheduleValidationResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.Venue;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.VenueType;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableEntryRepository;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AssessmentValidationServiceTest {

    private final AssessmentCandidateRepository candidateRepository =
            mock(AssessmentCandidateRepository.class);
    private final AssessmentInvigilatorRepository invigilatorRepository =
            mock(AssessmentInvigilatorRepository.class);
    private final AssessmentSessionRepository sessionRepository =
            mock(AssessmentSessionRepository.class);
    private final ClassSectionSubjectRepository assignmentRepository =
            mock(ClassSectionSubjectRepository.class);
    private final TimetableEntryRepository timetableEntryRepository =
            mock(TimetableEntryRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final AssessmentValidationService service = new AssessmentValidationService(
            candidateRepository, invigilatorRepository, sessionRepository, assignmentRepository,
            timetableEntryRepository, userRepository);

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
        when(sessionRepository.findPublishedForBranchBetweenExcluding(
                any(), any(), any(), any())).thenReturn(List.of());
        when(candidateRepository.findPublishedForBranchBetween(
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
    void venueCannotHostOverlappingSessions() {
        AssessmentSession published = session(sectionB, LocalDate.of(2026, 11, 21),
                "09:00", "11:00", venue);
        AssessmentSession draft = session(sectionA, LocalDate.of(2026, 11, 21),
                "10:00", "12:00", venue);
        when(sessionRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(draft));
        when(sessionRepository.findPublishedForBranchBetweenExcluding(
                eq(branch.getId()), any(), any(), eq(version.getId())))
                .thenReturn(List.of(published));

        ScheduleValidationResponse result = service.validate(assessment, version);

        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("VENUE_SESSION_OVERLAP");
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

        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("INVIGILATOR_SESSION_OVERLAP");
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
