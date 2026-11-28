package com.empuci.school_mgt_system.modules.academic.timetable.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.academic.scheduling.dto.response.ScheduleValidationResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.request.BulkTimetableEntriesRequest;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.request.CreateTimetableRequest;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.request.TimetableEntryRequest;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.request.UpdateTimetableRequest;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableDetailResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableEntryResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableVersionDetailResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.dto.response.TimetableVersionResponse;
import com.empuci.school_mgt_system.modules.academic.timetable.service.TimetableService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/timetables")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "timetables", displayName = "timetables")
public class TimetableController {

    private final TimetableService timetableService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_VIEW')")
    public ResponseEntity<List<TimetableSummaryResponse>> list(
            @RequestParam(required = false) UUID academicSessionId,
            @RequestParam(required = false) UUID termId) {
        return ResponseEntity.ok(timetableService.list(academicSessionId, termId));
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_CREATE')")
    public ResponseEntity<TimetableSummaryResponse> create(
            @Valid @RequestBody CreateTimetableRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(timetableService.create(request));
    }

    @GetMapping("/{timetableId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_VIEW')")
    public ResponseEntity<TimetableDetailResponse> get(@PathVariable UUID timetableId) {
        return ResponseEntity.ok(timetableService.get(timetableId));
    }

    @PatchMapping("/{timetableId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_UPDATE')")
    public ResponseEntity<TimetableSummaryResponse> update(
            @PathVariable UUID timetableId,
            @Valid @RequestBody UpdateTimetableRequest request) {
        return ResponseEntity.ok(timetableService.update(timetableId, request));
    }

    @DeleteMapping("/{timetableId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_DELETE')")
    public ResponseEntity<Void> delete(@PathVariable UUID timetableId) {
        timetableService.delete(timetableId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{timetableId}/versions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_VIEW')")
    public ResponseEntity<List<TimetableVersionResponse>> listVersions(
            @PathVariable UUID timetableId) {
        return ResponseEntity.ok(timetableService.listVersions(timetableId));
    }

    @PostMapping("/{timetableId}/versions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_UPDATE')")
    public ResponseEntity<TimetableVersionDetailResponse> createVersion(
            @PathVariable UUID timetableId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(timetableService.createVersion(timetableId));
    }

    @GetMapping("/{timetableId}/versions/{versionId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_VIEW')")
    public ResponseEntity<TimetableVersionDetailResponse> getVersion(
            @PathVariable UUID timetableId, @PathVariable UUID versionId) {
        return ResponseEntity.ok(timetableService.getVersion(timetableId, versionId));
    }

    @PostMapping("/{timetableId}/versions/{versionId}/validate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_UPDATE')")
    public ResponseEntity<ScheduleValidationResponse> validate(
            @PathVariable UUID timetableId, @PathVariable UUID versionId) {
        return ResponseEntity.ok(timetableService.validateVersion(timetableId, versionId));
    }

    @PostMapping("/{timetableId}/versions/{versionId}/publish")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_PUBLISH')")
    public ResponseEntity<TimetableVersionDetailResponse> publish(
            @PathVariable UUID timetableId, @PathVariable UUID versionId) {
        return ResponseEntity.ok(timetableService.publish(timetableId, versionId));
    }

    @GetMapping("/{timetableId}/entries")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_VIEW')")
    public ResponseEntity<TimetableVersionDetailResponse> entries(
            @PathVariable UUID timetableId,
            @RequestParam(required = false) UUID versionId) {
        return ResponseEntity.ok(timetableService.entries(timetableId, versionId));
    }

    @PostMapping("/{timetableId}/entries")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_UPDATE')")
    public ResponseEntity<TimetableEntryResponse> createEntry(
            @PathVariable UUID timetableId,
            @Valid @RequestBody TimetableEntryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(timetableService.createEntry(timetableId, request));
    }

    @PostMapping("/{timetableId}/entries/bulk")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_UPDATE')")
    public ResponseEntity<List<TimetableEntryResponse>> bulkEntries(
            @PathVariable UUID timetableId,
            @Valid @RequestBody BulkTimetableEntriesRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(timetableService.bulkCreateEntries(timetableId, request));
    }

    @PutMapping("/{timetableId}/entries/{entryId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_UPDATE')")
    public ResponseEntity<TimetableEntryResponse> updateEntry(
            @PathVariable UUID timetableId, @PathVariable UUID entryId,
            @Valid @RequestBody TimetableEntryRequest request) {
        return ResponseEntity.ok(timetableService.updateEntry(timetableId, entryId, request));
    }

    @DeleteMapping("/{timetableId}/entries/{entryId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TIMETABLE_UPDATE')")
    public ResponseEntity<Void> deleteEntry(
            @PathVariable UUID timetableId, @PathVariable UUID entryId) {
        timetableService.deleteEntry(timetableId, entryId);
        return ResponseEntity.noContent().build();
    }
}
