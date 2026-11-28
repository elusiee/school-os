package com.empuci.school_mgt_system.modules.assignment.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.assignment.dto.request.RecordCompletionRequest;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentRosterEntryResponse;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentStatsResponse;
import com.empuci.school_mgt_system.modules.assignment.enums.TrackingStatus;
import com.empuci.school_mgt_system.modules.assignment.service.AssignmentTrackingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/assignments")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "assignments_tracking", displayName = "assignments tracking")
public class AssignmentTrackingController {

    private final AssignmentTrackingService service;

    @GetMapping("/{id}/roster")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSIGNMENT_TRACK')")
    public Page<AssignmentRosterEntryResponse> roster(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) TrackingStatus status,
            @RequestParam(required = false) String search) {
        return service.roster(id, page, size, status, search);
    }

    @GetMapping("/{id}/stats")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSIGNMENT_TRACK')")
    public AssignmentStatsResponse stats(@PathVariable UUID id) {
        return service.stats(id);
    }

    /** Manual, teacher-owned status recording. Status and marks are independent. */
    @PatchMapping("/{id}/tracking/{studentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSIGNMENT_TRACK') or @authorizationEvaluator.hasPermission(authentication, 'ASSIGNMENT_SCORE')")
    public AssignmentRosterEntryResponse record(@PathVariable UUID id, @PathVariable UUID studentId,
                                                @Valid @RequestBody RecordCompletionRequest request) {
        return service.record(id, studentId, request);
    }
}
