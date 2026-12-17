package com.empuci.school_mgt_system.modules.academic.timetable.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.academic.timetable.controller.TimetableController;
import com.empuci.school_mgt_system.modules.academic.timetable.controller.TimetablePeriodController;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableDetailResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableEntryResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableVersionDetailResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableVersionResponse;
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
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Method;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Timetable read isolation for users whose only access comes from a Class Teacher appointment
 * (or any other section-scoped grant): they must see only lessons of accessible sections, never
 * learn about other sections through list, detail, version or entry endpoints, and fail closed when
 * they have no section access at all. Unrestricted administrators keep full visibility.
 */
class TimetableAppointmentIsolationTest {

    private final TimetableRepository timetableRepository = mock(TimetableRepository.class);
    private final TimetableVersionRepository versionRepository = mock(TimetableVersionRepository.class);
    private final TimetableEntryRepository entryRepository = mock(TimetableEntryRepository.class);
    private final TimetablePeriodRepository periodRepository = mock(TimetablePeriodRepository.class);
    private final TimetableValidationService validationService = mock(TimetableValidationService.class);
    private final ScheduleAccessService access = mock(ScheduleAccessService.class);
    private final AuditService audit = mock(AuditService.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final SecurityContextHelper securityContextHelper = mock(SecurityContextHelper.class);

    private final TimetableService service = new TimetableService(timetableRepository, versionRepository,
            entryRepository, periodRepository, validationService, access, audit, authorizationService,
            securityContextHelper);

    private Organization organization;
    private Branch branch;
    private AcademicSession academicSession;
    private Term term;
    private User teacher;
    private Subject subject;
    private TimetablePeriod period;
    private ClassSection sectionA; // the appointed section
    private ClassSection sectionB; // a section the user is NOT appointed to

    private Timetable ttWithAAndB;  // lessons in A and B
    private Timetable ttOnlyB;      // lessons in B only
    private Timetable ttEmpty;      // no lessons
    private TimetableVersion versionAAndB;
    private TimetableVersion versionOnlyB;
    private TimetableVersion versionEmpty;

    @BeforeEach
    void setUp() {
        organization = Organization.builder().id(UUID.randomUUID()).name("School").slug("school").build();
        branch = Branch.builder().id(UUID.randomUUID()).name("Main").organization(organization).build();
        academicSession = AcademicSession.builder().id(UUID.randomUUID()).name("2026/2027").build();
        term = Term.builder().id(UUID.randomUUID()).name("First Term").academicSession(academicSession).build();
        teacher = User.builder().id(UUID.randomUUID()).organization(organization)
                .firstName("Ada").lastName("Teacher").email("ada@school.test").build();
        subject = Subject.builder().id(UUID.randomUUID()).name("Maths").code("MTH")
                .organization(organization).isActive(true).build();
        period = TimetablePeriod.builder().id(UUID.randomUUID()).organization(organization).branch(branch)
                .name("Period 1").sequence(1).startTime(LocalTime.of(8, 0)).endTime(LocalTime.of(8, 45))
                .isBreak(false).isActive(true).build();
        sectionA = section("SS 3A");
        sectionB = section("SS 3B");

        ttWithAAndB = timetable("Mixed");
        ttOnlyB = timetable("B only");
        ttEmpty = timetable("Empty");
        versionAAndB = version(ttWithAAndB, 1);
        versionOnlyB = version(ttOnlyB, 1);
        versionEmpty = version(ttEmpty, 1);

        // Mixed timetable: 2 lessons in A, 3 lessons in B.
        when(entryRepository.findDetailedByVersionId(versionAAndB.getId())).thenReturn(List.of(
                entry(versionAAndB, sectionA, DayOfWeek.MONDAY), entry(versionAAndB, sectionA, DayOfWeek.TUESDAY),
                entry(versionAAndB, sectionB, DayOfWeek.MONDAY), entry(versionAAndB, sectionB, DayOfWeek.TUESDAY),
                entry(versionAAndB, sectionB, DayOfWeek.WEDNESDAY)));
        when(entryRepository.countByVersionId(versionAAndB.getId())).thenReturn(5L);
        when(entryRepository.findDetailedByVersionId(versionOnlyB.getId())).thenReturn(List.of(
                entry(versionOnlyB, sectionB, DayOfWeek.MONDAY)));
        when(entryRepository.countByVersionId(versionOnlyB.getId())).thenReturn(1L);
        when(entryRepository.findDetailedByVersionId(versionEmpty.getId())).thenReturn(List.of());
        when(entryRepository.countByVersionId(versionEmpty.getId())).thenReturn(0L);

        when(access.branchId()).thenReturn(branch.getId());
        when(access.organizationId()).thenReturn(organization.getId());
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(UUID.randomUUID());
        when(timetableRepository.searchByBranch(any(), any(), any()))
                .thenReturn(List.of(ttWithAAndB, ttOnlyB, ttEmpty));
        for (Timetable timetable : List.of(ttWithAAndB, ttOnlyB, ttEmpty)) {
            when(timetableRepository.findByIdAndBranchId(timetable.getId(), branch.getId()))
                    .thenReturn(Optional.of(timetable));
        }
        for (TimetableVersion v : List.of(versionAAndB, versionOnlyB, versionEmpty)) {
            when(versionRepository.findByTimetableIdOrderByVersionNumberDesc(v.getTimetable().getId()))
                    .thenReturn(List.of(v));
            when(versionRepository.findFirstByTimetableIdOrderByVersionNumberDesc(v.getTimetable().getId()))
                    .thenReturn(Optional.of(v));
            when(versionRepository.findByIdAndTimetableId(v.getId(), v.getTimetable().getId()))
                    .thenReturn(Optional.of(v));
        }
    }

    // ------------------------------------------------------------------ appointment-only user (section A)

    @Test
    void listShowsOnlyTimetablesContainingAnAccessibleSection() {
        scopedTo(sectionA);

        List<TimetableSummaryResponse> result = service.list(null, null);

        assertThat(result).extracting(TimetableSummaryResponse::id).containsExactly(ttWithAAndB.getId());
    }

    @Test
    void detailIsDeniedForTimetablesWithNoAccessibleSectionAndAllowedOtherwise() {
        scopedTo(sectionA);

        TimetableDetailResponse visible = service.get(ttWithAAndB.getId());
        assertThat(visible.timetable().id()).isEqualTo(ttWithAAndB.getId());
        // version metadata must not reveal lessons in sections the user cannot see
        assertThat(visible.versions()).extracting(TimetableVersionResponse::entryCount).containsExactly(2);

        assertThatThrownBy(() -> service.get(ttOnlyB.getId())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.get(ttEmpty.getId())).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void versionListIsDeniedForInvisibleTimetablesAndCountsOnlyVisibleLessons() {
        scopedTo(sectionA);

        List<TimetableVersionResponse> versions = service.listVersions(ttWithAAndB.getId());
        assertThat(versions).extracting(TimetableVersionResponse::entryCount).containsExactly(2);

        assertThatThrownBy(() -> service.listVersions(ttOnlyB.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.listVersions(ttEmpty.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void restrictedMetadataOmitsVersionsWithoutAccessibleSectionLessons() {
        scopedTo(sectionA);
        TimetableVersion hiddenVersion = version(ttWithAAndB, 2);
        hiddenVersion.setStatus(TimetableVersionStatus.DRAFT);
        when(versionRepository.findByTimetableIdOrderByVersionNumberDesc(ttWithAAndB.getId()))
                .thenReturn(List.of(hiddenVersion, versionAAndB));
        when(entryRepository.findDetailedByVersionId(hiddenVersion.getId()))
                .thenReturn(List.of(entry(hiddenVersion, sectionB, DayOfWeek.MONDAY)));

        TimetableDetailResponse detail = service.get(ttWithAAndB.getId());

        assertThat(detail.versions()).extracting(TimetableVersionResponse::id)
                .containsExactly(versionAAndB.getId());
        assertThat(detail.timetable().versionCount()).isEqualTo(1);
        assertThat(detail.timetable().activeVersionId()).isEqualTo(versionAAndB.getId());
        assertThat(detail.timetable().draftVersionId()).isNull();
        assertThat(service.listVersions(ttWithAAndB.getId()))
                .extracting(TimetableVersionResponse::id).containsExactly(versionAAndB.getId());
        assertThat(service.list(null, null)).singleElement()
                .extracting(TimetableSummaryResponse::versionCount).isEqualTo(1);
        assertThatThrownBy(() -> service.getVersion(ttWithAAndB.getId(), hiddenVersion.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void versionAndEntryEndpointsReturnOnlyAccessibleSectionLessons() {
        scopedTo(sectionA);

        TimetableVersionDetailResponse version = service.getVersion(ttWithAAndB.getId(), versionAAndB.getId());
        TimetableVersionDetailResponse entries = service.entries(ttWithAAndB.getId(), versionAAndB.getId());
        TimetableVersionDetailResponse defaultVersion = service.entries(ttWithAAndB.getId(), null);

        for (TimetableVersionDetailResponse detail : List.of(version, entries, defaultVersion)) {
            assertThat(detail.entries()).hasSize(2);
            assertThat(detail.entries()).extracting(TimetableEntryResponse::classSectionId)
                    .containsOnly(sectionA.getId());
            assertThat(detail.version().entryCount()).isEqualTo(2);
        }
    }

    @Test
    void versionAndEntryEndpointsDenyTimetablesWithNoAccessibleLessons() {
        scopedTo(sectionA);

        assertThatThrownBy(() -> service.getVersion(ttOnlyB.getId(), versionOnlyB.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.entries(ttOnlyB.getId(), versionOnlyB.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.entries(ttOnlyB.getId(), null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aSectionBAppointeeNeverSeesSectionALessons() {
        scopedTo(sectionB);

        assertThat(service.entries(ttWithAAndB.getId(), versionAAndB.getId()).entries())
                .extracting(TimetableEntryResponse::classSectionId).containsOnly(sectionB.getId())
                .hasSize(3);
    }

    @Test
    void aCallerWithBothSectionsSeesBoth() {
        scopedTo(sectionA, sectionB);

        assertThat(service.entries(ttWithAAndB.getId(), versionAAndB.getId()).entries()).hasSize(5);
        assertThat(service.list(null, null)).extracting(TimetableSummaryResponse::id)
                .containsExactlyInAnyOrder(ttWithAAndB.getId(), ttOnlyB.getId());
    }

    // ------------------------------------------------------------------ no access at all (fails closed)

    @Test
    void aCallerWithNoSectionAccessSeesNothing() {
        // e.g. a former Class Teacher whose appointment was replaced or cleared
        when(authorizationService.getAccessibleResourceIds(any(), any(), any(), any(), any()))
                .thenReturn(new ResourceAccess(false, Set.of()));

        assertThat(service.list(null, null)).isEmpty();
        assertThatThrownBy(() -> service.get(ttWithAAndB.getId())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.listVersions(ttWithAAndB.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.getVersion(ttWithAAndB.getId(), versionAAndB.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.entries(ttWithAAndB.getId(), versionAAndB.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ------------------------------------------------------------------ unrestricted administrators

    @Test
    void unrestrictedAdministratorsKeepFullVisibility() {
        when(authorizationService.getAccessibleResourceIds(any(), any(), any(), any(), any()))
                .thenReturn(new ResourceAccess(true, Set.of()));

        assertThat(service.list(null, null)).hasSize(3);
        assertThat(service.get(ttEmpty.getId()).timetable().id()).isEqualTo(ttEmpty.getId());
        assertThat(service.listVersions(ttWithAAndB.getId()))
                .extracting(TimetableVersionResponse::entryCount).containsExactly(5);
        assertThat(service.entries(ttWithAAndB.getId(), versionAAndB.getId()).entries()).hasSize(5);
    }

    // ------------------------------------------------------------------ mutation / publish permission guard

    @Test
    void everyMutatingTimetableEndpointRequiresAManagementPermissionNotJustView() {
        List<String> checked = new ArrayList<>();
        for (Method method : TimetableController.class.getDeclaredMethods()) {
            boolean mutating = method.isAnnotationPresent(PostMapping.class)
                    || method.isAnnotationPresent(PutMapping.class)
                    || method.isAnnotationPresent(PatchMapping.class)
                    || method.isAnnotationPresent(DeleteMapping.class);
            if (!mutating) continue;
            PreAuthorize guard = method.getAnnotation(PreAuthorize.class);
            assertThat(guard).as("%s must be guarded", method.getName()).isNotNull();
            assertThat(guard.value()).as("%s must not be satisfied by TIMETABLE_VIEW", method.getName())
                    .doesNotContain("TIMETABLE_VIEW")
                    .matches(v -> v.contains("TIMETABLE_CREATE") || v.contains("TIMETABLE_UPDATE")
                            || v.contains("TIMETABLE_DELETE") || v.contains("TIMETABLE_PUBLISH"));
            checked.add(method.getName());
        }
        assertThat(checked).isNotEmpty().contains("publish", "createEntry", "deleteEntry");
    }

    @Test
    void periodManagementEndpointsRequireTheirDedicatedPermission() {
        List<String> checked = new ArrayList<>();
        for (Method method : TimetablePeriodController.class.getDeclaredMethods()) {
            boolean mutating = method.isAnnotationPresent(PostMapping.class)
                    || method.isAnnotationPresent(PutMapping.class)
                    || method.isAnnotationPresent(PatchMapping.class)
                    || method.isAnnotationPresent(DeleteMapping.class);
            if (!mutating) continue;
            PreAuthorize guard = method.getAnnotation(PreAuthorize.class);
            assertThat(guard).as("%s must be guarded", method.getName()).isNotNull();
            assertThat(guard.value()).as("%s must require period management", method.getName())
                    .contains("TIMETABLE_MANAGE_PERIODS")
                    .doesNotContain("TIMETABLE_VIEW");
            checked.add(method.getName());
        }
        assertThat(checked).isNotEmpty().contains("create", "update", "deactivate", "reactivate");
    }

    @Test
    void mutationRejectsTimetableOutsideTheActiveBranchBeforeReadingVersions() {
        Branch otherBranch = Branch.builder().id(UUID.randomUUID()).name("Other")
                .organization(organization).build();
        Timetable otherBranchTimetable = Timetable.builder().id(UUID.randomUUID())
                .organization(organization).branch(otherBranch).academicSession(academicSession)
                .term(term).name("Other branch").build();
        when(timetableRepository.findForUpdate(otherBranchTimetable.getId()))
                .thenReturn(Optional.of(otherBranchTimetable));

        assertThatThrownBy(() -> service.createVersion(otherBranchTimetable.getId()))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(versionRepository, never()).save(any(TimetableVersion.class));
    }

    // ------------------------------------------------------------------ helpers

    private void scopedTo(ClassSection... sections) {
        Set<UUID> ids = new java.util.HashSet<>();
        for (ClassSection s : sections) ids.add(s.getId());
        when(authorizationService.getAccessibleResourceIds(any(), any(), any(), any(), any()))
                .thenReturn(new ResourceAccess(false, ids));
    }

    private ClassSection section(String name) {
        return ClassSection.builder().id(UUID.randomUUID()).branch(branch).organization(organization)
                .name(name).isActive(true).build();
    }

    private Timetable timetable(String name) {
        return Timetable.builder().id(UUID.randomUUID()).organization(organization).branch(branch)
                .academicSession(academicSession).term(term).name(name).build();
    }

    private TimetableVersion version(Timetable timetable, int number) {
        return TimetableVersion.builder().id(UUID.randomUUID()).timetable(timetable).versionNumber(number)
                .status(TimetableVersionStatus.PUBLISHED).build();
    }

    private TimetableEntry entry(TimetableVersion version, ClassSection section, DayOfWeek day) {
        return TimetableEntry.builder().id(UUID.randomUUID()).version(version).classSection(section)
                .subject(subject).teacher(teacher).dayOfWeek(day).startPeriod(period).endPeriod(period)
                .groupId(UUID.randomUUID()).build();
    }
}
