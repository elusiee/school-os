package com.empuci.school_mgt_system.modules.academic.scheduling.service;

import com.empuci.school_mgt_system.modules.academic.scheduling.dto.request.UpdatePublicSettingsRequest;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.PublicSettingsResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.SchedulePublicSettings;
import com.empuci.school_mgt_system.modules.academic.scheduling.repository.SchedulePublicSettingsRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SchedulePublicSettingsServiceTest {

    private final SchedulePublicSettingsRepository settingsRepository =
            mock(SchedulePublicSettingsRepository.class);
    private final ScheduleAccessService access = mock(ScheduleAccessService.class);
    private final AuditService audit = mock(AuditService.class);
    private final SchedulePublicSettingsService service =
            new SchedulePublicSettingsService(settingsRepository, access, audit);

    private Organization organization;
    private Branch branch;
    private User actor;

    @BeforeEach
    void setUp() {
        organization = Organization.builder().id(UUID.randomUUID()).name("School").slug("school").build();
        branch = Branch.builder().id(UUID.randomUUID()).name("Main").organization(organization).build();
        actor = User.builder().id(UUID.randomUUID()).organization(organization)
                .firstName("Admin").lastName("User").email("admin@school.test").build();

        when(access.organizationId()).thenReturn(organization.getId());
        when(access.branchId()).thenReturn(branch.getId());
        when(access.organization()).thenReturn(organization);
        when(access.branch()).thenReturn(branch);
        when(access.currentActor()).thenReturn(actor);
        when(settingsRepository.save(any(SchedulePublicSettings.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void missingSettingsRowMeansEveryPublicFeatureIsDisabled() {
        when(settingsRepository.findByOrganizationIdAndBranchId(
                organization.getId(), branch.getId())).thenReturn(Optional.empty());

        PublicSettingsResponse response = service.get();

        assertThat(response.branchId()).isEqualTo(branch.getId());
        assertThat(response.publicTimetableEnabled()).isFalse();
        assertThat(response.publicShowTeacherNames()).isFalse();
        assertThat(response.publicShowRoomNames()).isFalse();
        assertThat(response.publicTimetableSearchEngineIndexing()).isFalse();
        assertThat(response.publicAssessmentsEnabled()).isFalse();
        assertThat(response.publicAssessmentsShowInvigilatorNames()).isFalse();
        assertThat(response.publicAssessmentsShowVenues()).isFalse();
        assertThat(response.publicAssessmentsSearchEngineIndexing()).isFalse();
        assertThat(response.publicFormsEnabled()).isFalse();
    }

    @Test
    void enablingTheTimetableDoesNotEnableAssessments() {
        SchedulePublicSettings settings = defaultSettings();
        when(settingsRepository.findByOrganizationIdAndBranchId(
                organization.getId(), branch.getId())).thenReturn(Optional.of(settings));

        PublicSettingsResponse response = service.updateTimetable(
                new UpdatePublicSettingsRequest(true, null, null, null, null, null, null, null, null));

        assertThat(response.publicTimetableEnabled()).isTrue();
        assertThat(response.publicAssessmentsEnabled()).isFalse();
    }

    @Test
    void enablingAssessmentsDoesNotEnableTheTimetable() {
        SchedulePublicSettings settings = defaultSettings();
        when(settingsRepository.findByOrganizationIdAndBranchId(
                organization.getId(), branch.getId())).thenReturn(Optional.of(settings));

        PublicSettingsResponse response = service.updateAssessments(
                new UpdatePublicSettingsRequest(null, null, null, null, true, null, null, null, null));

        assertThat(response.publicAssessmentsEnabled()).isTrue();
        assertThat(response.publicTimetableEnabled()).isFalse();
    }

    @Test
    void timetableUpdateLeavesAssessmentDisclosureFlagsUntouched() {
        SchedulePublicSettings settings = defaultSettings();
        settings.setPublicAssessmentsEnabled(true);
        settings.setPublicAssessmentsShowVenues(true);
        when(settingsRepository.findByOrganizationIdAndBranchId(
                organization.getId(), branch.getId())).thenReturn(Optional.of(settings));

        PublicSettingsResponse response = service.updateTimetable(
                new UpdatePublicSettingsRequest(true, true, true, true, null, null, null, null, null));

        assertThat(response.publicTimetableEnabled()).isTrue();
        assertThat(response.publicShowTeacherNames()).isTrue();
        assertThat(response.publicShowRoomNames()).isTrue();
        assertThat(response.publicTimetableSearchEngineIndexing()).isTrue();
        assertThat(response.publicAssessmentsEnabled()).isTrue();
        assertThat(response.publicAssessmentsShowVenues()).isTrue();
    }

    @Test
    void assessmentUpdateLeavesTimetableDisclosureFlagsUntouched() {
        SchedulePublicSettings settings = defaultSettings();
        settings.setPublicTimetableEnabled(true);
        settings.setPublicShowTeacherNames(true);
        when(settingsRepository.findByOrganizationIdAndBranchId(
                organization.getId(), branch.getId())).thenReturn(Optional.of(settings));

        PublicSettingsResponse response = service.updateAssessments(
                new UpdatePublicSettingsRequest(null, null, null, null, true, true, true, true, null));

        assertThat(response.publicAssessmentsEnabled()).isTrue();
        assertThat(response.publicAssessmentsShowInvigilatorNames()).isTrue();
        assertThat(response.publicAssessmentsShowVenues()).isTrue();
        assertThat(response.publicAssessmentsSearchEngineIndexing()).isTrue();
        assertThat(response.publicTimetableEnabled()).isTrue();
        assertThat(response.publicShowTeacherNames()).isTrue();
    }

    @Test
    void updatingSettingsIsAudited() {
        SchedulePublicSettings settings = defaultSettings();
        when(settingsRepository.findByOrganizationIdAndBranchId(
                organization.getId(), branch.getId())).thenReturn(Optional.of(settings));

        PublicSettingsResponse response = service.updateTimetable(
                new UpdatePublicSettingsRequest(true, null, null, null, null, null, null, null, null));

        verify(audit).record(eq(actor), eq("UPDATE"), eq("TIMETABLE_PUBLIC_SETTINGS"),
                eq(settings.getId()), any(String.class));
        assertThat(response.updatedAt()).isNull();
    }

    @Test
    void enablingFormsDoesNotEnableTimetableOrAssessments() {
        SchedulePublicSettings settings = defaultSettings();
        when(settingsRepository.findByOrganizationIdAndBranchId(
                organization.getId(), branch.getId())).thenReturn(Optional.of(settings));

        PublicSettingsResponse response = service.updateForms(
                new UpdatePublicSettingsRequest(null, null, null, null, null, null, null, null, true));

        assertThat(response.publicFormsEnabled()).isTrue();
        assertThat(response.publicTimetableEnabled()).isFalse();
        assertThat(response.publicAssessmentsEnabled()).isFalse();
        verify(audit).record(eq(actor), eq("UPDATE"), eq("FORM_PUBLIC_SETTINGS"),
                eq(settings.getId()), any(String.class));
    }


    private SchedulePublicSettings defaultSettings() {
        SchedulePublicSettings settings = SchedulePublicSettings.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .branch(branch)
                .build();
        return settings;
    }
}
