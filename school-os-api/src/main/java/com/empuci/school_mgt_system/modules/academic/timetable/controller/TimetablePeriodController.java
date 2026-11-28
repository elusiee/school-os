package com.empuci.school_mgt_system.modules.academic.timetable.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.TimetablePeriodResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.request.TimetablePeriodRequest;
import com.empuci.school_mgt_system.modules.academic.timetable.service.TimetablePeriodService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/timetable-periods")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "timetables", displayName = "timetables")
public class TimetablePeriodController {

    private final TimetablePeriodService periodService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_VIEW')")
    public ResponseEntity<List<TimetablePeriodResponse>> list(
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return ResponseEntity.ok(periodService.list(includeInactive));
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_MANAGE_PERIODS')")
    public ResponseEntity<TimetablePeriodResponse> create(
            @Valid @RequestBody TimetablePeriodRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(periodService.create(request));
    }

    @PutMapping("/{periodId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_MANAGE_PERIODS')")
    public ResponseEntity<TimetablePeriodResponse> update(
            @PathVariable UUID periodId,
            @Valid @RequestBody TimetablePeriodRequest request) {
        return ResponseEntity.ok(periodService.update(periodId, request));
    }

    @PostMapping("/{periodId}/deactivate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_MANAGE_PERIODS')")
    public ResponseEntity<TimetablePeriodResponse> deactivate(@PathVariable UUID periodId) {
        return ResponseEntity.ok(periodService.deactivate(periodId));
    }

    @PostMapping("/{periodId}/reactivate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_MANAGE_PERIODS')")
    public ResponseEntity<TimetablePeriodResponse> reactivate(@PathVariable UUID periodId) {
        return ResponseEntity.ok(periodService.reactivate(periodId));
    }
}
