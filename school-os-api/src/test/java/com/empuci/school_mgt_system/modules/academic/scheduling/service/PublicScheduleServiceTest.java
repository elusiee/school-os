package com.empuci.school_mgt_system.modules.academic.scheduling.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentType;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.InvigilatorRole;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicAssessmentResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi.PublicTimetableResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.SchedulePublicSettings;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.Venue;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.VenueType;
import com.empuci.school_mgt_system.modules.academic.scheduling.repository.SchedulePublicSettingsRepository;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.Timetable;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableEntry;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetablePeriod;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersion;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableEntryRepository;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableVersionRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PublicScheduleServiceTest {

    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final BranchRepository branchRepository = mock(BranchRepository.class);
    private final SchedulePublicSettingsRepository settingsRepository =
            mock(SchedulePublicSettingsRepository.class);
    private final TimetableVersionRepository versionRepository = mock(TimetableVersionRepository.class);
    private final TimetableEntryRepository entryRepository = mock(TimetableEntryRepository.class);
    private final AssessmentSessionRepository assessmentSessionRepository =
            mock(AssessmentSessionRepository.class);

    private final PublicScheduleService service = new PublicScheduleService(
            organizationRepository, branchRepository, settingsRepository, versionRepository,
            entryRepository, assessmentSessionRepository);

    private Organization organization;
    private Branch branch;
    private SchedulePublicSettings settings;

    @BeforeEach
    void setUp() {
        organization = Organization.builder().id(UUID.randomUUID()).name("Springfield High")
                .slug("springfield").build();
        branch = Branch.builder().id(UUID.randomUUID()).name("Main Campus")
                .organization(organization).build();
        settings = SchedulePublicSettings.builder().id(UUID.randomUUID())
                .organization(organization).branch(branch).build();
        when(organizationRepository.findBySlug("springfield")).thenReturn(Optional.of(organization));
        when(branchRepository.findByIdAndOrganizationId(branch.getId(), organization.getId()))
                .thenReturn(Optional.of(branch));
        when(settingsRepository.findByOrganizationIdAndBranchId(
                organization.getId(), branch.getId())).thenReturn(Optional.of(settings));
    }

    @Test
    void publicTimetableIsDisabledByDefault() {
        assertThatThrownBy(() -> service.timetable("springfield", branch.getId(), null, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void publicAssessmentsAreDisabledByDefault() {
        assertThatThrownBy(() -> service.assessments("springfield", branch.getId(), null, null, null, null, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void enablingTimetableDoesNotEnableAssessments() {
        settings.setPublicTimetableEnabled(true);

        assertThatThrownBy(() -> service.assessments("springfield", branch.getId(), null, null, null, null, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void enablingAssessmentsDoesNotEnableTimetable() {
        settings.setPublicAssessmentsEnabled(true);

        assertThatThrownBy(() -> service.timetable("springfield", branch.getId(), null, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void timetableMasksTeacherAndRoomNamesUntilExplicitlyEnabled() {
        settings.setPublicTimetableEnabled(true);
        TimetableVersion version = publishedTimetableVersion();
        TimetableEntry entry = timetableEntry(version);
        when(versionRepository.findPublishedByBranch(branch.getId(), null))
                .thenReturn(List.of(version));
        when(entryRepository.findDetailedByVersionId(version.getId())).thenReturn(List.of(entry));

        PublicTimetableResponse response = service.timetable("springfield", branch.getId(), null, null);

        assertThat(response.entries()).hasSize(1);
        assertThat(response.entries().get(0).teacherName()).isNull();
        assertThat(response.entries().get(0).venueName()).isNull();
        assertThat(response.periods()).hasSize(1);
        assertThat(response.searchEngineIndexing()).isFalse();
    }

    @Test
    void assessmentMasksInvigilatorAndVenueNamesUntilExplicitlyEnabled() {
        settings.setPublicAssessmentsEnabled(true);
        AssessmentSession session = publishedAssessmentSession();
        when(assessmentSessionRepository.findPublishedByBranchBetween(eq(branch.getId()), any(), any()))
                .thenReturn(List.of(session));

        PublicAssessmentResponse response =
                service.assessments("springfield", branch.getId(), null, null, null, null, null);

        assertThat(response.assessments()).hasSize(1);
        assertThat(response.assessments().get(0).sessions()).hasSize(1);
        assertThat(response.assessments().get(0).sessions().get(0).venueName()).isNull();
        assertThat(response.assessments().get(0).sessions().get(0).invigilatorNames()).isEmpty();
        assertThat(response.assessments().get(0).sessions().get(0).classSectionNames())
                .containsExactly("A");
    }

    private TimetableVersion publishedTimetableVersion() {
        AcademicSession academicSession = AcademicSession.builder().id(UUID.randomUUID())
                .name("2026/2027").build();
        Term term = Term.builder().id(UUID.randomUUID()).name("First Term").build();
        Timetable timetable = Timetable.builder().id(UUID.randomUUID()).organization(organization)
                .branch(branch).academicSession(academicSession).term(term).name("Main").build();
        Map<String, Object> period = new LinkedHashMap<>();
        period.put("name", "Period 1");
        period.put("sequence", 1);
        period.put("startTime", "08:00");
        period.put("endTime", "08:45");
        period.put("isBreak", false);
        return TimetableVersion.builder().id(UUID.randomUUID()).timetable(timetable)
                .versionNumber(1).periodSnapshot(List.of(period))
                .publishedAt(OffsetDateTime.now()).build();
    }

    private TimetableEntry timetableEntry(TimetableVersion version) {
        ClassSection section = ClassSection.builder().id(UUID.randomUUID()).branch(branch)
                .organization(organization).name("A").build();
        Subject subject = Subject.builder().id(UUID.randomUUID()).name("Maths").code("MTH")
                .organization(organization).build();
        User teacher = User.builder().id(UUID.randomUUID()).organization(organization)
                .firstName("Ada").lastName("Teacher").email("ada@school.test").build();
        Venue venue = Venue.builder().id(UUID.randomUUID()).organization(organization).branch(branch)
                .name("Room 1").venueType(VenueType.CLASSROOM).isActive(true).build();
        TimetablePeriod period = TimetablePeriod.builder().id(UUID.randomUUID())
                .organization(organization).branch(branch).name("Period 1").sequence(1)
                .startTime(LocalTime.of(8, 0)).endTime(LocalTime.of(8, 45)).build();
        return TimetableEntry.builder().id(UUID.randomUUID()).version(version)
                .classSection(section).subject(subject).teacher(teacher).venue(venue)
                .dayOfWeek(DayOfWeek.MONDAY).startPeriod(period).endPeriod(period)
                .groupId(UUID.randomUUID()).build();
    }

    private AssessmentSession publishedAssessmentSession() {
        AcademicSession academicSession = AcademicSession.builder().id(UUID.randomUUID())
                .name("2026/2027").build();
        Term term = Term.builder().id(UUID.randomUUID()).name("First Term").build();
        Assessment assessment = Assessment.builder().id(UUID.randomUUID()).organization(organization)
                .branch(branch).academicSession(academicSession).term(term).name("Finals")
                .assessmentType(AssessmentType.FINAL_EXAMINATION)
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2026, 11, 25)).build();
        AssessmentVersion version = AssessmentVersion.builder().id(UUID.randomUUID())
                .assessment(assessment).versionNumber(1).build();
        Subject subject = Subject.builder().id(UUID.randomUUID()).name("Maths").code("MTH")
                .organization(organization).build();
        Venue venue = Venue.builder().id(UUID.randomUUID()).organization(organization).branch(branch)
                .name("Hall").venueType(VenueType.EXAMINATION_HALL).build();
        User invigilator = User.builder().id(UUID.randomUUID()).organization(organization)
                .firstName("Ivy").lastName("Invigilator").email("ivy@school.test").build();
        AssessmentSession session = AssessmentSession.builder().id(UUID.randomUUID())
                .version(version).subject(subject).assessmentDate(LocalDate.of(2026, 11, 21))
                .startTime(LocalTime.of(9, 0)).endTime(LocalTime.of(11, 0))
                .venue(venue).status(AssessmentSessionStatus.SCHEDULED).build();
        ClassSection section = ClassSection.builder().id(UUID.randomUUID()).branch(branch)
                .organization(organization).name("A").build();
        session.setClassSections(new java.util.LinkedHashSet<>(List.of(
                AssessmentSessionClass.builder().id(UUID.randomUUID()).session(session)
                        .classSection(section).build())));
        session.setInvigilators(new java.util.LinkedHashSet<>(List.of(
                AssessmentInvigilator.builder().id(UUID.randomUUID()).session(session)
                        .user(invigilator).invigilatorRole(InvigilatorRole.INVIGILATOR).build())));
        return session;
    }
}
