package com.empuci.school_mgt_system.modules.academic.timetable.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ValidationIssueResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleValidationException;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.request.TimetableEntryRequest;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableVersionDetailResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.Timetable;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableEntry;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetablePeriod;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersion;
import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetableVersionStatus;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableEntryRepository;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetablePeriodRepository;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableRepository;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableVersionRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TimetableLifecycleServiceTest {

    private final TimetableRepository timetableRepository = mock(TimetableRepository.class);
    private final TimetableVersionRepository versionRepository = mock(TimetableVersionRepository.class);
    private final TimetableEntryRepository entryRepository = mock(TimetableEntryRepository.class);
    private final TimetablePeriodRepository periodRepository = mock(TimetablePeriodRepository.class);
    private final TimetableValidationService validationService = mock(TimetableValidationService.class);
    private final ScheduleAccessService access = mock(ScheduleAccessService.class);
    private final AuditService audit = mock(AuditService.class);
    private final com.empuci.school_mgt_system.common.service.AuthorizationService authorizationService = mock(com.empuci.school_mgt_system.common.service.AuthorizationService.class);
    private final com.empuci.school_mgt_system.security.SecurityContextHelper securityContextHelper = mock(com.empuci.school_mgt_system.security.SecurityContextHelper.class);

    private final TimetableService service = new TimetableService(timetableRepository,
            versionRepository, entryRepository, periodRepository, validationService, access, audit,
            authorizationService, securityContextHelper);

    private Organization organization;
    private Branch branch;
    private User admin;
    private Timetable timetable;
    private TimetableVersion published;
    private TimetableVersion draft;
    private ClassSection section;
    private Subject subject;
    private TimetablePeriod period;

    @BeforeEach
    void setUp() {
        when(authorizationService.getAccessibleResourceIds(any(), any(), any(), any(), any()))
                .thenReturn(new com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess(true, java.util.Set.of()));
        organization = Organization.builder().id(UUID.randomUUID()).name("School").slug("school").build();
        branch = Branch.builder().id(UUID.randomUUID()).name("Main").organization(organization).build();
        admin = User.builder().id(UUID.randomUUID()).organization(organization)
                .firstName("Admin").lastName("User").email("admin@school.test").build();
        com.empuci.school_mgt_system.security.TenantContext.setOrganizationId(organization.getId());
        com.empuci.school_mgt_system.security.TenantContext.setUserId(admin.getId());
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(admin.getId());
        AcademicSession academicSession = AcademicSession.builder().id(UUID.randomUUID())
                .name("2026/2027").build();
        Term term = Term.builder().id(UUID.randomUUID()).name("First Term")
                .academicSession(academicSession).build();
        timetable = Timetable.builder().id(UUID.randomUUID()).organization(organization)
                .branch(branch).academicSession(academicSession).term(term).name("Main").build();
        published = TimetableVersion.builder().id(UUID.randomUUID()).timetable(timetable)
                .versionNumber(1).status(TimetableVersionStatus.PUBLISHED).build();
        draft = TimetableVersion.builder().id(UUID.randomUUID()).timetable(timetable)
                .versionNumber(2).status(TimetableVersionStatus.DRAFT).build();
        section = ClassSection.builder().id(UUID.randomUUID()).branch(branch)
                .organization(organization).name("A").isActive(true).build();
        subject = Subject.builder().id(UUID.randomUUID()).name("Maths").code("MTH")
                .organization(organization).isActive(true).build();
        period = TimetablePeriod.builder().id(UUID.randomUUID()).organization(organization)
                .branch(branch).name("Period 1").sequence(1).startTime(LocalTime.of(8, 0))
                .endTime(LocalTime.of(8, 45)).isBreak(false).isActive(true).build();

        when(access.organizationId()).thenReturn(organization.getId());
        when(access.branchId()).thenReturn(branch.getId());
        when(access.organization()).thenReturn(organization);
        when(access.branch()).thenReturn(branch);
        when(access.currentActor()).thenReturn(admin);
        when(authorizationService.hasPermission(eq(admin.getId()), eq(organization.getId()),
                eq(branch.getId()), any())).thenReturn(true);
        when(authorizationService.hasResourceAccess(eq(admin.getId()), eq(organization.getId()),
                eq(branch.getId()), eq("TIMETABLE_UPDATE"),
                eq(com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS_SECTION),
                any())).thenReturn(true);
        when(access.classSection(any())).thenReturn(section);
        when(access.subject(any())).thenReturn(subject);
        when(access.staff(any())).thenReturn(admin);
        when(timetableRepository.findForUpdate(timetable.getId())).thenReturn(Optional.of(timetable));
        when(versionRepository.save(any(TimetableVersion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(entryRepository.save(any(TimetableEntry.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(entryRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(periodRepository.findByBranchIdAndIsActiveTrueOrderBySequenceAsc(branch.getId()))
                .thenReturn(List.of(period));
        when(periodRepository.findByIdAndBranchId(period.getId(), branch.getId()))
                .thenReturn(Optional.of(period));
    }

    @Test
    void publishingANewVersionSupersedesTheActivePublishedVersion() {
        when(versionRepository.findForUpdate(draft.getId())).thenReturn(Optional.of(draft));
        when(entryRepository.findDetailedByVersionId(draft.getId())).thenReturn(List.of());
        when(versionRepository.findFirstByTimetableIdAndStatusOrderByVersionNumberDesc(
                timetable.getId(), TimetableVersionStatus.PUBLISHED)).thenReturn(Optional.of(published));

        service.publish(timetable.getId(), draft.getId());

        assertThat(draft.getStatus()).isEqualTo(TimetableVersionStatus.PUBLISHED);
        assertThat(draft.getPublishedAt()).isNotNull();
        assertThat(draft.getPublishedBy()).isEqualTo(admin);
        assertThat(published.getStatus()).isEqualTo(TimetableVersionStatus.SUPERSEDED);
        assertThat(published.getSupersededAt()).isNotNull();
        // Publication must take the pessimistic lock before checking the active version.
        verify(versionRepository).findForUpdate(draft.getId());
        verify(versionRepository).saveAndFlush(published);
        verify(versionRepository).save(draft);
    }

    @Test
    void anAlreadyPublishedVersionCannotBePublishedAgain() {
        when(versionRepository.findForUpdate(published.getId())).thenReturn(Optional.of(published));

        assertThatThrownBy(() -> service.publish(timetable.getId(), published.getId()))
                .isInstanceOf(ConflictException.class);

        assertThat(published.getStatus()).isEqualTo(TimetableVersionStatus.PUBLISHED);
        verify(versionRepository, never()).save(any(TimetableVersion.class));
    }

    @Test
    void editingAPublishedTimetableCreatesANewDraftAndLeavesHistoryIntact() {
        TimetableEntry historicalEntry = TimetableEntry.builder().id(UUID.randomUUID())
                .version(published).classSection(section).subject(subject).teacher(admin)
                .dayOfWeek(DayOfWeek.MONDAY).startPeriod(period).endPeriod(period)
                .groupId(UUID.randomUUID()).build();
        when(versionRepository.findFirstByTimetableIdOrderByVersionNumberDesc(timetable.getId()))
                .thenReturn(Optional.of(published));
        when(versionRepository.findFirstByTimetableIdAndStatusOrderByVersionNumberDesc(
                timetable.getId(), TimetableVersionStatus.PUBLISHED)).thenReturn(Optional.of(published));
        when(versionRepository.findMaxVersionNumber(timetable.getId())).thenReturn(1);
        when(entryRepository.findDetailedByVersionId(any()))
                .thenReturn(new ArrayList<>(List.of(historicalEntry)));

        service.createEntry(timetable.getId(), new TimetableEntryRequest(section.getId(),
                subject.getId(), admin.getId(), null, DayOfWeek.MONDAY, period.getId(),
                period.getId(), null));

        ArgumentCaptor<TimetableVersion> savedVersion = ArgumentCaptor.forClass(TimetableVersion.class);
        verify(versionRepository).save(savedVersion.capture());
        assertThat(savedVersion.getValue().getVersionNumber()).isEqualTo(2);
        assertThat(savedVersion.getValue().getStatus()).isEqualTo(TimetableVersionStatus.DRAFT);
        assertThat(published.getStatus()).isEqualTo(TimetableVersionStatus.PUBLISHED);
        assertThat(historicalEntry.getVersion()).isEqualTo(published);
    }

    @Test
    void validationFailurePreventsPublication() {
        when(versionRepository.findForUpdate(draft.getId())).thenReturn(Optional.of(draft));
        when(entryRepository.findDetailedByVersionId(draft.getId())).thenReturn(List.of());
        when(versionRepository.findFirstByTimetableIdAndStatusOrderByVersionNumberDesc(
                timetable.getId(), TimetableVersionStatus.PUBLISHED)).thenReturn(Optional.of(published));
        org.mockito.Mockito.doThrow(new ScheduleValidationException("Invalid schedule",
                        List.of(ValidationIssueResponse.of("CLASS_SLOT_CONFLICT", "Conflict"))))
                .when(validationService).assertValid(eq(timetable), eq(draft), any());

        assertThatThrownBy(() -> service.publish(timetable.getId(), draft.getId()))
                .isInstanceOf(ScheduleValidationException.class);

        assertThat(draft.getStatus()).isEqualTo(TimetableVersionStatus.DRAFT);
        assertThat(published.getStatus()).isEqualTo(TimetableVersionStatus.PUBLISHED);
        verify(versionRepository, never()).save(any(TimetableVersion.class));
    }

    @Test
    void restrictedAppointmentViewReturnsOnlyEntriesInAccessibleSections() {
        ClassSection otherSection = ClassSection.builder().id(UUID.randomUUID()).branch(branch)
                .organization(organization).name("B").isActive(true).build();
        TimetableEntry allowedEntry = TimetableEntry.builder().id(UUID.randomUUID())
                .version(draft).classSection(section).subject(subject).teacher(admin)
                .dayOfWeek(DayOfWeek.MONDAY).startPeriod(period).endPeriod(period).build();
        TimetableEntry deniedEntry = TimetableEntry.builder().id(UUID.randomUUID())
                .version(draft).classSection(otherSection).subject(subject).teacher(admin)
                .dayOfWeek(DayOfWeek.MONDAY).startPeriod(period).endPeriod(period).build();
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(admin.getId());
        when(authorizationService.getAccessibleResourceIds(
                admin.getId(), organization.getId(), branch.getId(),
                "TIMETABLE_VIEW", com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS_SECTION))
                .thenReturn(new com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess(
                        false, Set.of(section.getId())));
        when(timetableRepository.findByIdAndBranchId(timetable.getId(), branch.getId()))
                .thenReturn(Optional.of(timetable));
        when(versionRepository.findByTimetableIdOrderByVersionNumberDesc(timetable.getId()))
                .thenReturn(List.of(draft));
        when(versionRepository.findByIdAndTimetableId(draft.getId(), timetable.getId()))
                .thenReturn(Optional.of(draft));
        when(entryRepository.findDetailedByVersionId(draft.getId()))
                .thenReturn(List.of(allowedEntry, deniedEntry));

        TimetableVersionDetailResponse detail = service.entries(timetable.getId(), draft.getId());

        assertThat(detail.entries()).extracting(com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableEntryResponse::classSectionId)
                .containsExactly(section.getId());
    }

    @Test
    void timetableMutationRejectsAnEntryForAnInaccessibleSection() {
        ClassSection deniedSection = ClassSection.builder().id(UUID.randomUUID()).branch(branch)
                .organization(organization).name("B").isActive(true).build();
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(admin.getId());
        when(authorizationService.hasPermission(admin.getId(), organization.getId(), branch.getId(),
                "TIMETABLE_UPDATE")).thenReturn(true);
        when(access.classSection(deniedSection.getId())).thenReturn(deniedSection);
        when(authorizationService.hasResourceAccess(
                admin.getId(), organization.getId(), branch.getId(),
                "TIMETABLE_UPDATE",
                com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS_SECTION,
                deniedSection.getId())).thenReturn(false);
        when(versionRepository.findFirstByTimetableIdOrderByVersionNumberDesc(timetable.getId()))
                .thenReturn(Optional.of(draft));

        assertThatThrownBy(() -> service.createEntry(timetable.getId(), new TimetableEntryRequest(
                deniedSection.getId(), subject.getId(), admin.getId(), null,
                DayOfWeek.MONDAY, period.getId(), period.getId(), null)))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);

        verify(entryRepository, never()).save(any(TimetableEntry.class));
    }

    @Test
    void publishingVersionWithEntriesOutsideAccessibleSectionsIsRejected() {
        ClassSection deniedSection = ClassSection.builder().id(UUID.randomUUID()).branch(branch)
                .organization(organization).name("B").isActive(true).build();
        TimetableEntry allowedEntry = TimetableEntry.builder().id(UUID.randomUUID())
                .version(draft).classSection(section).subject(subject).teacher(admin)
                .dayOfWeek(DayOfWeek.MONDAY).startPeriod(period).endPeriod(period).build();
        TimetableEntry deniedEntry = TimetableEntry.builder().id(UUID.randomUUID())
                .version(draft).classSection(deniedSection).subject(subject).teacher(admin)
                .dayOfWeek(DayOfWeek.TUESDAY).startPeriod(period).endPeriod(period).build();
        when(authorizationService.getAccessibleResourceIds(
                admin.getId(), organization.getId(), branch.getId(), "TIMETABLE_PUBLISH",
                com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS_SECTION))
                .thenReturn(new com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess(
                        false, Set.of(section.getId())));
        when(versionRepository.findForUpdate(draft.getId())).thenReturn(Optional.of(draft));
        when(entryRepository.findDetailedByVersionId(draft.getId()))
                .thenReturn(List.of(allowedEntry, deniedEntry));

        assertThatThrownBy(() -> service.publish(timetable.getId(), draft.getId()))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);

        verify(validationService, never()).assertValid(eq(timetable), eq(draft), any());
        verify(versionRepository, never()).save(any(TimetableVersion.class));
    }
}
