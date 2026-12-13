package com.empuci.school_mgt_system.modules.academic.scheduling.service;

import com.empuci.school_mgt_system.modules.academic.scheduling.dto.request.UpdatePublicSettingsRequest;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.PublicSettingsResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.SchedulePublicSettings;
import com.empuci.school_mgt_system.modules.academic.scheduling.repository.SchedulePublicSettingsRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Independent public-visibility settings for the regular timetable and the assessment
 * schedule. Every flag defaults to false and is read on every public request, so revoking
 * access takes effect immediately (there is no settings cache).
 */
@Service
@RequiredArgsConstructor
public class SchedulePublicSettingsService {

    private final SchedulePublicSettingsRepository settingsRepository;
    private final ScheduleAccessService access;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PublicSettingsResponse get() {
        return settings(access.organizationId(), access.branchId());
    }

    /**
     * Effective settings for a branch. Missing rows mean "everything disabled".
     */
    @Transactional(readOnly = true)
    public PublicSettingsResponse settings(UUID organizationId, UUID branchId) {
        return settingsRepository.findByOrganizationIdAndBranchId(organizationId, branchId)
                .map(SchedulePublicSettingsService::toResponse)
                .orElseGet(() -> new PublicSettingsResponse(
                        branchId,
                        false, false, false, false,
                        false, false, false, false,
                        false,
                        null));
    }

    @Transactional
    public PublicSettingsResponse updateTimetable(UpdatePublicSettingsRequest request) {
        SchedulePublicSettings settings = currentOrDefault();
        if (request.publicTimetableEnabled() != null) {
            settings.setPublicTimetableEnabled(request.publicTimetableEnabled());
        }
        if (request.publicShowTeacherNames() != null) {
            settings.setPublicShowTeacherNames(request.publicShowTeacherNames());
        }
        if (request.publicShowRoomNames() != null) {
            settings.setPublicShowRoomNames(request.publicShowRoomNames());
        }
        if (request.publicTimetableSearchEngineIndexing() != null) {
            settings.setPublicTimetableSearchEngineIndexing(
                    request.publicTimetableSearchEngineIndexing());
        }
        return save(settings, "TIMETABLE_PUBLIC_SETTINGS", "Public timetable settings updated.");
    }

    @Transactional
    public PublicSettingsResponse updateAssessments(UpdatePublicSettingsRequest request) {
        SchedulePublicSettings settings = currentOrDefault();
        if (request.publicAssessmentsEnabled() != null) {
            settings.setPublicAssessmentsEnabled(request.publicAssessmentsEnabled());
        }
        if (request.publicAssessmentsShowInvigilatorNames() != null) {
            settings.setPublicAssessmentsShowInvigilatorNames(
                    request.publicAssessmentsShowInvigilatorNames());
        }
        if (request.publicAssessmentsShowVenues() != null) {
            settings.setPublicAssessmentsShowVenues(request.publicAssessmentsShowVenues());
        }
        if (request.publicAssessmentsSearchEngineIndexing() != null) {
            settings.setPublicAssessmentsSearchEngineIndexing(
                    request.publicAssessmentsSearchEngineIndexing());
        }
        return save(settings, "ASSESSMENT_PUBLIC_SETTINGS", "Public assessment settings updated.");
    }

    @Transactional
    public PublicSettingsResponse updateForms(UpdatePublicSettingsRequest request) {
        SchedulePublicSettings settings = currentOrDefault();
        if (request.publicFormsEnabled() != null) {
            settings.setPublicFormsEnabled(request.publicFormsEnabled());
        }
        return save(settings, "FORM_PUBLIC_SETTINGS", "Public form settings updated.");
    }

    private SchedulePublicSettings currentOrDefault() {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        return settingsRepository.findByOrganizationIdAndBranchId(organizationId, branchId)
                .orElseGet(() -> SchedulePublicSettings.builder()
                        .organization(access.organization())
                        .branch(access.branch())
                        .build());
    }

    private PublicSettingsResponse save(SchedulePublicSettings settings, String entityType,
                                        String details) {
        settings.setUpdatedBy(access.currentActor());
        SchedulePublicSettings saved = settingsRepository.save(settings);
        audit.record(access.currentActor(), "UPDATE", entityType, saved.getId(), details);
        return toResponse(saved);
    }

    static PublicSettingsResponse toResponse(SchedulePublicSettings settings) {
        return new PublicSettingsResponse(
                settings.getBranch().getId(),
                Boolean.TRUE.equals(settings.getPublicTimetableEnabled()),
                Boolean.TRUE.equals(settings.getPublicShowTeacherNames()),
                Boolean.TRUE.equals(settings.getPublicShowRoomNames()),
                Boolean.TRUE.equals(settings.getPublicTimetableSearchEngineIndexing()),
                Boolean.TRUE.equals(settings.getPublicAssessmentsEnabled()),
                Boolean.TRUE.equals(settings.getPublicAssessmentsShowInvigilatorNames()),
                Boolean.TRUE.equals(settings.getPublicAssessmentsShowVenues()),
                Boolean.TRUE.equals(settings.getPublicAssessmentsSearchEngineIndexing()),
                Boolean.TRUE.equals(settings.getPublicFormsEnabled()),
                settings.getUpdatedAt());
    }
}
