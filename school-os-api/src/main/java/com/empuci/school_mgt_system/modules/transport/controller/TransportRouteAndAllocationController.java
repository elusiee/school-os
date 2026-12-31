package com.empuci.school_mgt_system.modules.transport.controller;

import com.empuci.school_mgt_system.modules.transport.dto.TransportFoundationDtos.HistoryEntryResponse;
import com.empuci.school_mgt_system.modules.transport.dto.TransportRouteAndAllocationDtos.*;
import com.empuci.school_mgt_system.modules.transport.entity.TransportStudentAllocation;
import com.empuci.school_mgt_system.modules.transport.service.TransportAllocationService;
import com.empuci.school_mgt_system.modules.transport.service.TransportRouteService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Phase F — Transportation T2 API (service calendars, routes, revisions, stops,
 * schedules, student allocations, approval queue, and capacity snapshots).
 * Mounted under /{schoolSlug}/api/v1/transport via WebConfig.
 */
@RestController
@RequestMapping("/transport")
@RequiredArgsConstructor
public class TransportRouteAndAllocationController {

    private final TransportRouteService routeService;
    private final TransportAllocationService allocationService;

    // ---------------- Service Calendars ----------------

    @GetMapping("/calendars")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_VIEW')")
    public ResponseEntity<List<ServiceCalendarResponse>> listCalendars() {
        return ResponseEntity.ok(routeService.listCalendars(requireOrg(), requireBranch()));
    }

    @PostMapping("/calendars")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_MANAGE')")
    public ResponseEntity<ServiceCalendarResponse> createCalendar(@Valid @RequestBody CreateServiceCalendarRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(routeService.createCalendar(requireOrg(), requireBranch(), req));
    }

    // ---------------- Routes, Revisions, Stops & Schedules ----------------

    @GetMapping("/routes")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_VIEW')")
    public ResponseEntity<List<RouteResponse>> listRoutes() {
        return ResponseEntity.ok(routeService.listRoutes(requireOrg(), requireBranch()));
    }

    @PostMapping("/routes")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_MANAGE')")
    public ResponseEntity<RouteResponse> createRoute(@Valid @RequestBody CreateRouteRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(routeService.createRoute(requireOrg(), requireBranch(), req));
    }

    @PatchMapping("/routes/{routeId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_MANAGE')")
    public ResponseEntity<RouteResponse> updateRouteStatus(
            @PathVariable UUID routeId, @Valid @RequestBody UpdateRouteStatusRequest req) {
        return ResponseEntity.ok(routeService.updateRouteStatus(requireOrg(), requireBranch(), routeId, req));
    }

    @GetMapping("/routes/{routeId}/revisions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_VIEW')")
    public ResponseEntity<List<RouteRevisionResponse>> listRevisions(@PathVariable UUID routeId) {
        return ResponseEntity.ok(routeService.listRevisions(requireOrg(), requireBranch(), routeId));
    }

    @PostMapping("/routes/{routeId}/revisions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_MANAGE')")
    public ResponseEntity<RouteRevisionResponse> createRevision(
            @PathVariable UUID routeId, @Valid @RequestBody CreateRouteRevisionRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(routeService.createRevision(requireOrg(), requireBranch(), routeId, req));
    }

    @PostMapping("/routes/{routeId}/revisions/{revisionId}/publish")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_MANAGE')")
    public ResponseEntity<RouteRevisionResponse> publishRevision(
            @PathVariable UUID routeId, @PathVariable UUID revisionId) {
        return ResponseEntity.ok(routeService.publishRevision(requireOrg(), requireBranch(), routeId, revisionId));
    }

    @GetMapping("/routes/{routeId}/history")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_VIEW')")
    public ResponseEntity<List<HistoryEntryResponse>> listRouteHistory(@PathVariable UUID routeId) {
        return ResponseEntity.ok(routeService.listRouteHistory(requireOrg(), requireBranch(), routeId));
    }

    @GetMapping("/revisions/{revisionId}/stops")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_VIEW')")
    public ResponseEntity<List<RouteStopResponse>> listStops(@PathVariable UUID revisionId) {
        return ResponseEntity.ok(routeService.listStops(requireOrg(), requireBranch(), revisionId));
    }

    @PostMapping("/revisions/{revisionId}/stops")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_MANAGE')")
    public ResponseEntity<RouteStopResponse> addStop(
            @PathVariable UUID revisionId, @Valid @RequestBody AddRouteStopRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(routeService.addStop(requireOrg(), requireBranch(), revisionId, req));
    }

    @PatchMapping("/stops/{stopId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_MANAGE')")
    public ResponseEntity<RouteStopResponse> updateStopStatus(
            @PathVariable UUID stopId, @Valid @RequestBody UpdateRouteStopStatusRequest req) {
        return ResponseEntity.ok(routeService.updateStopStatus(requireOrg(), requireBranch(), stopId, req));
    }

    @GetMapping("/schedules")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_VIEW')")
    public ResponseEntity<List<RouteScheduleResponse>> listSchedules(@RequestParam(required = false) UUID routeId) {
        return ResponseEntity.ok(routeService.listSchedules(requireOrg(), requireBranch(), routeId));
    }

    @PostMapping("/schedules")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ROUTE_MANAGE')")
    public ResponseEntity<RouteScheduleResponse> createSchedule(@Valid @RequestBody CreateRouteScheduleRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(routeService.createSchedule(requireOrg(), requireBranch(), req));
    }

    @GetMapping("/routes/{routeId}/capacity")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ALLOCATION_VIEW')")
    public ResponseEntity<RouteCapacitySnapshot> routeCapacity(
            @PathVariable UUID routeId,
            @RequestParam TransportStudentAllocation.Direction direction,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(allocationService.routeCapacity(requireOrg(), requireBranch(), routeId, direction, from, to));
    }

    // ---------------- Student Allocations ----------------

    @GetMapping("/allocations")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ALLOCATION_VIEW')")
    public ResponseEntity<List<AllocationResponse>> listAllocations(
            @RequestParam(required = false) TransportStudentAllocation.Status status) {
        return ResponseEntity.ok(allocationService.listAllocations(requireOrg(), requireBranch(), status));
    }

    @PostMapping("/allocations")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ALLOCATION_CREATE') or @authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ALLOCATION_OVERRIDE')")
    public ResponseEntity<List<AllocationResponse>> createAllocation(@Valid @RequestBody CreateAllocationRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(allocationService.createAllocationRequest(requireOrg(), requireBranch(), req));
    }

    @PostMapping("/allocations/{allocationId}/approve")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ALLOCATION_APPROVE')")
    public ResponseEntity<AllocationResponse> approveAllocation(
            @PathVariable UUID allocationId, @RequestBody(required = false) AllocationDecisionRequest req) {
        return ResponseEntity.ok(allocationService.approveAllocation(requireOrg(), requireBranch(), allocationId, req));
    }

    @PostMapping("/allocations/{allocationId}/reject")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ALLOCATION_APPROVE')")
    public ResponseEntity<AllocationResponse> rejectAllocation(
            @PathVariable UUID allocationId, @RequestBody(required = false) AllocationDecisionRequest req) {
        return ResponseEntity.ok(allocationService.rejectAllocation(requireOrg(), requireBranch(), allocationId, req));
    }

    @PostMapping("/allocations/{allocationId}/cancel")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ALLOCATION_APPROVE')")
    public ResponseEntity<AllocationResponse> cancelAllocation(
            @PathVariable UUID allocationId, @RequestBody(required = false) CancelAllocationRequest req) {
        return ResponseEntity.ok(allocationService.cancelAllocation(requireOrg(), requireBranch(), allocationId, req));
    }

    @GetMapping("/allocations/{allocationId}/history")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ALLOCATION_VIEW')")
    public ResponseEntity<List<HistoryEntryResponse>> listAllocationHistory(@PathVariable UUID allocationId) {
        return ResponseEntity.ok(allocationService.listAllocationHistory(requireOrg(), requireBranch(), allocationId));
    }

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Organisation context is required");
        }
        return orgId;
    }

    private UUID requireBranch() {
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Active branch context is required");
        }
        return branchId;
    }
}
