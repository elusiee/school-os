package com.empuci.school_mgt_system.modules.academic.timetable.service;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ScheduleValidationResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.Venue;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.VenueType;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.Timetable;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableEntry;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetablePeriod;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersion;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetablePeriodRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TimetableValidationServiceTest {

    private final TimetablePeriodRepository periodRepository = mock(TimetablePeriodRepository.class);
    private final ClassSectionSubjectRepository assignmentRepository =
            mock(ClassSectionSubjectRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final TimetableValidationService service = new TimetableValidationService(
            periodRepository, assignmentRepository, userRepository);

    private Organization organization;
    private Branch branch;
    private Timetable timetable;
    private TimetableVersion version;
    private TimetablePeriod period1;
    private TimetablePeriod period2;
    private TimetablePeriod period3;
    private Subject subject;
    private User teacher;
    private ClassSection sectionA;
    private ClassSection sectionB;
    private Venue venue;

    @BeforeEach
    void setUp() {
        organization = Organization.builder().id(UUID.randomUUID()).name("School").slug("school").build();
        branch = Branch.builder().id(UUID.randomUUID()).name("Main").organization(organization).build();
        timetable = Timetable.builder().id(UUID.randomUUID())
                .organization(organization).branch(branch).name("Term timetable").build();
        version = TimetableVersion.builder().id(UUID.randomUUID())
                .timetable(timetable).versionNumber(1).build();
        period1 = period(1, "P1", "08:00", "08:45");
        period2 = period(2, "P2", "08:45", "09:30");
        period3 = period(3, "P3", "09:30", "10:15");
        subject = Subject.builder().id(UUID.randomUUID()).name("Maths").code("MTH")
                .organization(organization).isActive(true).build();
        teacher = staff("Ada", "Teacher");
        sectionA = section("A");
        sectionB = section("B");
        venue = Venue.builder().id(UUID.randomUUID()).organization(organization).branch(branch)
                .name("Room 1").venueType(VenueType.CLASSROOM).capacity(40).isActive(true)
                .isExamVenue(false).build();

        when(periodRepository.findByBranchIdOrderBySequenceAsc(branch.getId()))
                .thenReturn(List.of(period1, period2, period3));
        when(userRepository.existsStaffAssignmentInBranch(teacher.getId(),
                organization.getId(), branch.getId())).thenReturn(true);
        assignTeacher(sectionA, teacher);
        assignTeacher(sectionB, teacher);
    }

    @Test
    void validLessonPasses() {
        ScheduleValidationResponse result = service.validate(timetable, version,
                List.of(entry(sectionA, period1, period1, UUID.randomUUID(), venue)));

        assertThat(result.valid()).isTrue();
        assertThat(result.errors()).isEmpty();
    }

    @Test
    void classSectionCannotHaveTwoLessonsInTheSamePeriod() {
        ScheduleValidationResponse result = service.validate(timetable, version, List.of(
                entry(sectionA, period1, period1, UUID.randomUUID(), null),
                entry(sectionA, period1, period1, UUID.randomUUID(), null)));

        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("CLASS_SLOT_CONFLICT");
    }

    @Test
    void teacherCannotTeachTwoSectionsAtOnce() {
        ScheduleValidationResponse result = service.validate(timetable, version, List.of(
                entry(sectionA, period2, period2, UUID.randomUUID(), null),
                entry(sectionB, period2, period2, UUID.randomUUID(), null)));

        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("TEACHER_SLOT_CONFLICT");
    }

    @Test
    void roomCannotHostTwoLessonsAtOnce() {
        ScheduleValidationResponse result = service.validate(timetable, version, List.of(
                entry(sectionA, period3, period3, UUID.randomUUID(), venue),
                entry(sectionB, period3, period3, UUID.randomUUID(), venue)));

        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("VENUE_SLOT_CONFLICT");
    }

    @Test
    void doublePeriodMustBeConsecutive() {
        UUID groupId = UUID.randomUUID();
        ScheduleValidationResponse result = service.validate(timetable, version, List.of(
                entry(sectionA, period1, period1, groupId, null),
                entry(sectionA, period3, period3, groupId, null)));

        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("NON_CONSECUTIVE_LESSON_GROUP");
    }

    @Test
    void subjectMustBeAssignedToTheClassSection() {
        when(assignmentRepository.findByClassSectionIdAndSubjectId(
                sectionA.getId(), subject.getId())).thenReturn(Optional.empty());

        ScheduleValidationResponse result = service.validate(timetable, version,
                List.of(entry(sectionA, period1, period1, UUID.randomUUID(), null)));

        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("SUBJECT_NOT_ELIGIBLE");
    }

    @Test
    void lessonMustUseTheAssignedSubjectTeacher() {
        User other = staff("Other", "Teacher");
        when(assignmentRepository.findByClassSectionIdAndSubjectId(
                sectionA.getId(), subject.getId())).thenReturn(Optional.of(
                ClassSectionSubject.builder().id(UUID.randomUUID()).classSection(sectionA)
                        .subject(subject).teacher(other).build()));

        ScheduleValidationResponse result = service.validate(timetable, version,
                List.of(entry(sectionA, period1, period1, UUID.randomUUID(), null)));

        assertThat(result.errors()).extracting(issue -> issue.code())
                .contains("TEACHER_NOT_ELIGIBLE");
    }

    private void assignTeacher(ClassSection section, User user) {
        when(assignmentRepository.findByClassSectionIdAndSubjectId(section.getId(), subject.getId()))
                .thenReturn(Optional.of(ClassSectionSubject.builder().id(UUID.randomUUID())
                        .classSection(section).subject(subject).teacher(user).build()));
    }

    private TimetablePeriod period(int sequence, String name, String start, String end) {
        return TimetablePeriod.builder().id(UUID.randomUUID()).organization(organization)
                .branch(branch).name(name).sequence(sequence)
                .startTime(LocalTime.parse(start)).endTime(LocalTime.parse(end))
                .isBreak(false).isActive(true).build();
    }

    private User staff(String first, String last) {
        return User.builder().id(UUID.randomUUID()).organization(organization)
                .firstName(first).lastName(last).email(first + "@school.test")
                .isActive(true).build();
    }

    private ClassSection section(String name) {
        return ClassSection.builder().id(UUID.randomUUID()).branch(branch)
                .organization(organization).name(name).isActive(true).build();
    }

    private TimetableEntry entry(ClassSection section, TimetablePeriod start, TimetablePeriod end,
                                 UUID groupId, Venue room) {
        return TimetableEntry.builder().id(UUID.randomUUID()).version(version)
                .classSection(section).subject(subject).teacher(teacher).venue(room)
                .dayOfWeek(DayOfWeek.MONDAY).startPeriod(start).endPeriod(end)
                .groupId(groupId).build();
    }
}
