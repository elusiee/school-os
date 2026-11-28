package com.empuci.school_mgt_system.modules.academic.scheduling.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.academic.scheduling.dto.request.VenueRequest;
import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.VenueResponse;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.VenueService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/venues")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "timetables", displayName = "timetables")
public class VenueController {

    private final VenueService venueService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_VIEW')")
    public ResponseEntity<List<VenueResponse>> list(
            @RequestParam(defaultValue = "false") boolean includeInactive,
            @RequestParam(defaultValue = "false") boolean examOnly) {
        return ResponseEntity.ok(venueService.list(includeInactive, examOnly));
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_MANAGE_ROOMS')"
            + " or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_VENUES')")
    public ResponseEntity<VenueResponse> create(@Valid @RequestBody VenueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(venueService.create(request));
    }

    @PutMapping("/{venueId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_MANAGE_ROOMS')"
            + " or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_VENUES')")
    public ResponseEntity<VenueResponse> update(
            @PathVariable UUID venueId,
            @Valid @RequestBody VenueRequest request) {
        return ResponseEntity.ok(venueService.update(venueId, request));
    }

    @PostMapping("/{venueId}/deactivate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_MANAGE_ROOMS')"
            + " or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_VENUES')")
    public ResponseEntity<VenueResponse> deactivate(@PathVariable UUID venueId) {
        return ResponseEntity.ok(venueService.deactivate(venueId));
    }

    @PostMapping("/{venueId}/reactivate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_MANAGE_ROOMS')"
            + " or @authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_MANAGE_VENUES')")
    public ResponseEntity<VenueResponse> reactivate(@PathVariable UUID venueId) {
        return ResponseEntity.ok(venueService.reactivate(venueId));
    }
}
