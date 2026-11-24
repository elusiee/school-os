package com.empuci.school_mgt_system.modules.academic.scheduling.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentType;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.CandidateSource;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.PersonalTimetableResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.StudentAssessmentScheduleResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.Timetable;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableEntry;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetablePeriod;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersion;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableEntryRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentRelationship;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PersonalScheduleServiceTest {

    private final ScheduleAccessService access = mock(ScheduleAccessService.class);
    private final TimetableEntryRepository timetableEntryRepository = mock(TimetableEntryRepository.class);
    private final ClassSectionSubjectRepository assignmentRepository =
            mock(ClassSectionSubjectRepository.class);
    private final AssessmentSessionRepository sessionRepository = mock(AssessmentSessionRepository.class);
    private final AssessmentCandidateRepository candidateRepository =
            mock(AssessmentCandidateRepository.class);
    private final AssessmentInvigilatorRepository invigilatorRepository =
            mock(AssessmentInvigilatorRepository.class);
    private final StudentProfileRepository studentProfileRepository =
            mock(StudentProfileRepository.class);
    private final ParentStudentMappingRepository parentStudentMappingRepository =
            mock(ParentStudentMappingRepository.class);

    private final PersonalScheduleService service = new PersonalScheduleService(
            access, timetableEntryRepository, assignmentRepository, sessionRepository,
            candidateRepository, invigilatorRepository, studentProfileRepository,
            parentStudentMappingRepository);

    private Organization organization;
    private Branch branch;
    private User parent;
    private StudentProfile student;
    private ClassSection section;
    private TimetableVersion version;

    @BeforeEach
    void setUp() {
        organization = Organization.builder().id(UUID.randomUUID()).name("School").slug("school").build();
        branch = Branch.builder().id(UUID.randomUUID()).name("Main").organization(organization).build();
        parent = User.builder().id(UUID.randomUUID()).organization(organization)
                .firstName("Pat").lastName("Parent").email("pat@school.test").build();

        AcademicSession academicSession = AcademicSession.builder().id(UUID.randomUUID())
                .name("2026/2027").build();
        Term term = Term.builder().id(UUID.randomUUID()).name("First Term")
                .academicSession(academicSession).build();
        Timetable timetable = Timetable.builder().id(UUID.randomUUID()).organization(organization)
                .branch(branch).academicSession(academicSession).term(term).name("Main timetable").build();
        version = TimetableVersion.builder().id(UUID.randomUUID()).timetable(timetable)
                .versionNumber(1).periodSnapshot(List.of()).build();

        section = ClassSection.builder().id(UUID.randomUUID()).branch(branch)
                .organization(organization).name("JSS 1A").isActive(true).build();
        student = StudentProfile.builder().id(UUID.randomUUID()).organization(organization)
                .branch(branch).currentClassSection(section).firstName("Sam").lastName("Learner")
                .admissionNumber("ADM-1").enrollmentStatus(EnrollmentStatus.ACTIVE).build();

        when(access.currentActor()).thenReturn(parent);
        when(access.organizationId()).thenReturn(organization.getId());
        when(access.branchId()).thenReturn(branch.getId());
    }

    @Test
    void unlinkedParentCannotReadAChildTimetable() {
        when(parentStudentMappingRepository.findByParentStudentAndOrganization(
                parent.getId(), student.getId(), organization.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.childTimetable(student.getId(), null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode().value()).isEqualTo(403));

        verifyNoInteractions(studentProfileRepository, timetableEntryRepository);
    }

    @Test
    void unlinkedParentCannotReadAChildAssessmentSchedule() {
        when(parentStudentMappingRepository.findByParentStudentAndOrganization(
                parent.getId(), student.getId(), organization.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.childAssessments(student.getId(), null, null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode().value()).isEqualTo(403));

        verifyNoInteractions(candidateRepository);
    }

    @Test
    void linkedParentSeesTheChildTimetableScopedToTheChildsBranch() {
        mockParentLink();
        when(studentProfileRepository.findById(student.getId())).thenReturn(Optional.of(student));
        when(timetableEntryRepository.findPublishedBySection(branch.getId(), section.getId(), null))
                .thenReturn(List.of(timetableEntry(UUID.randomUUID())));

        List<PersonalTimetableResponse> response = service.childTimetable(student.getId(), null);

        assertThat(response).hasSize(1);
        assertThat(response.get(0).classSectionName()).isEqualTo("JSS 1A");
        assertThat(response.get(0).entries()).hasSize(1);
        verify(timetableEntryRepository)
                .findPublishedBySection(branch.getId(), section.getId(), null);
    }

    @Test
    void childTimetableDoesNotLoadAnotherOrganizationsStudent() {
        mockParentLink();
        StudentProfile foreign = StudentProfile.builder().id(student.getId())
                .organization(Organization.builder().id(UUID.randomUUID()).name("Other").build())
                .branch(branch).currentClassSection(section).firstName("Sam").lastName("Learner")
                .build();
        when(studentProfileRepository.findById(student.getId())).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service.childTimetable(student.getId(), null))
                .isInstanceOf(com.empuci.school_mgt_system.common.exception.ResourceNotFoundException.class);
        verifyNoInteractions(timetableEntryRepository);
    }

    @Test
    void childAssessmentScheduleHonoursDateFilterAndExcludesWithdrawnCandidates() {
        mockParentLink();
        when(studentProfileRepository.findById(student.getId())).thenReturn(Optional.of(student));

        AssessmentSession first = assessmentSession(LocalDate.of(2026, 11, 20));
        AssessmentSession second = assessmentSession(LocalDate.of(2026, 11, 30));
        when(candidateRepository.findPublishedForStudent(student.getId())).thenReturn(List.of(
                candidate(first, false),
                candidate(second, true),
                candidate(second, true)));

        StudentAssessmentScheduleResponse response =
                service.childAssessments(student.getId(), LocalDate.of(2026, 11, 25),
                        LocalDate.of(2026, 12, 1));

        assertThat(response.studentProfileId()).isEqualTo(student.getId());
        assertThat(response.studentName()).isEqualTo("Sam Learner");
        assertThat(response.sessions()).hasSize(1);
        assertThat(response.sessions().get(0).assessmentDate())
                .isEqualTo(LocalDate.of(2026, 11, 30));
    }

    @Test
    void staffTimetableIsGroupedByPublishedVersion() {
        UUID termId = UUID.randomUUID();
        when(timetableEntryRepository.findPublishedByTeacher(branch.getId(), parent.getId(), termId))
                .thenReturn(List.of(timetableEntry(UUID.randomUUID()), timetableEntry(UUID.randomUUID())));

        List<PersonalTimetableResponse> response = service.myTimetable(termId);

        assertThat(response).hasSize(1);
        assertThat(response.get(0).entries()).hasSize(2);
        assertThat(response.get(0).versionId()).isEqualTo(version.getId());
    }

    @Test
    void staffAssessmentsUseTheSectionsTheyTeach() {
        UUID termId = UUID.randomUUID();
        Subject subject = Subject.builder().id(UUID.randomUUID()).name("Maths").code("MTH")
                .organization(organization).build();
        when(assignmentRepository.findByTeacherId(parent.getId())).thenReturn(List.of(
                ClassSectionSubject.builder().id(UUID.randomUUID()).classSection(section)
                        .subject(subject).teacher(parent).build()));
        AssessmentSession session = assessmentSession(LocalDate.of(2026, 11, 20));
        when(sessionRepository.findPublishedForClassSectionsBetween(
                branch.getId(), List.of(section.getId()), null, null))
                .thenReturn(List.of(session));

        assertThat(service.myAssessments(termId, null, null)).hasSize(1);
    }

    @Test
    void staffWithoutTeachingAssignmentsHaveNoAssessmentSchedule() {
        when(assignmentRepository.findByTeacherId(parent.getId())).thenReturn(List.of());

        assertThat(service.myAssessments(null, null, null)).isEmpty();
        verify(sessionRepository, never()).findPublishedForClassSectionsBetween(any(), any(), any(), any());
    }

    private void mockParentLink() {
        when(parentStudentMappingRepository.findByParentStudentAndOrganization(
                parent.getId(), student.getId(), organization.getId())).thenReturn(Optional.of(
                ParentStudentMapping.builder().id(UUID.randomUUID()).parent(parent)
                        .studentProfile(student).relationship(ParentStudentRelationship.GUARDIAN)
                        .build()));
    }

    private TimetableEntry timetableEntry(UUID groupId) {
        Subject subject = Subject.builder().id(UUID.randomUUID()).name("Maths").code("MTH")
                .organization(organization).build();
        TimetablePeriod period = TimetablePeriod.builder().id(UUID.randomUUID())
                .organization(organization).branch(branch).name("Period 1").sequence(1)
                .startTime(LocalTime.of(8, 0)).endTime(LocalTime.of(8, 45))
                .isBreak(false).isActive(true).build();
        return TimetableEntry.builder().id(UUID.randomUUID()).version(version)
                .classSection(section).subject(subject).teacher(parent)
                .dayOfWeek(DayOfWeek.MONDAY).startPeriod(period).endPeriod(period)
                .groupId(groupId).build();
    }

    private AssessmentSession assessmentSession(LocalDate date) {
        Assessment assessment = Assessment.builder().id(UUID.randomUUID()).organization(organization)
                .branch(branch).name("Finals").assessmentType(AssessmentType.FINAL_EXAMINATION)
                .startDate(LocalDate.of(2026, 11, 20)).endDate(LocalDate.of(2026, 11, 30)).build();
        AssessmentVersion assessmentVersion = AssessmentVersion.builder().id(UUID.randomUUID())
                .assessment(assessment).versionNumber(1).build();
        Subject subject = Subject.builder().id(UUID.randomUUID()).name("Maths").code("MTH")
                .organization(organization).build();
        return AssessmentSession.builder().id(UUID.randomUUID()).version(assessmentVersion)
                .subject(subject).assessmentDate(date).startTime(LocalTime.of(9, 0))
                .endTime(LocalTime.of(11, 0)).build();
    }

    private AssessmentCandidate candidate(AssessmentSession session, boolean included) {
        return AssessmentCandidate.builder().id(UUID.randomUUID()).session(session)
                .studentProfile(student).source(CandidateSource.CLASS_DERIVED)
                .included(included).build();
    }
}
