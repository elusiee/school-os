package com.empuci.school_mgt_system.modules.academic.scheduling.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.academic.scheduling.dto.request.UpdatePublicSettingsRequest;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.PublicSettingsResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.SchedulePublicSettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/schedule-public-settings")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "timetables", displayName = "timetables")
public class SchedulePublicSettingsController {

    private final SchedulePublicSettingsService settingsService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_MANAGE_PUBLIC_ACCESS')"
            + " or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_PUBLIC_ACCESS')"
            + " or @authorizationEvaluator.hasPermission(authentication, 'FORM_MANAGE_PUBLIC_ACCESS')")
    public ResponseEntity<PublicSettingsResponse> get() {
        return ResponseEntity.ok(settingsService.get());
    }

    @PutMapping("/timetable")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_MANAGE_PUBLIC_ACCESS')")
    public ResponseEntity<PublicSettingsResponse> updateTimetable(
            @Valid @RequestBody UpdatePublicSettingsRequest request) {
        return ResponseEntity.ok(settingsService.updateTimetable(request));
    }

    @PutMapping("/assessments")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_PUBLIC_ACCESS')")
    public ResponseEntity<PublicSettingsResponse> updateAssessments(
            @Valid @RequestBody UpdatePublicSettingsRequest request) {
        return ResponseEntity.ok(settingsService.updateAssessments(request));
    }

    @PutMapping("/forms")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FORM_MANAGE_PUBLIC_ACCESS')")
    public ResponseEntity<PublicSettingsResponse> updateForms(
            @Valid @RequestBody UpdatePublicSettingsRequest request) {
        return ResponseEntity.ok(settingsService.updateForms(request));
    }
}
