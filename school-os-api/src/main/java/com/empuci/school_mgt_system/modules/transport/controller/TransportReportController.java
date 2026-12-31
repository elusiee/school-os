package com.empuci.school_mgt_system.modules.transport.controller;

import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.transport.entity.*;
import com.empuci.school_mgt_system.modules.transport.repository.*;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Phase G — Operational Transportation report endpoint (gated by TRANSPORT_REPORT_VIEW).
 *
 * <p>Strictly fleet/routes/allocations: NEVER exposes staff credential documents/numbers,
 * GPS location history (D10), Finance pricing (D9), or passenger manifests (T3).</p>
 */
@RestController
@RequestMapping("/transport/reports")
@RequiredArgsConstructor
public class TransportReportController {

    public record RouteUtilizationRow(UUID routeId, String code, String name, int seatCapacity, long approvedAm, long approvedPm, long pendingRequests) {}
    public record TransportOperationalReport(
            UUID branchId,
            long totalProviders,
            Map<String, Long> vehiclesByStatus,
            Map<String, Long> vehiclesByOwnership,
            long activeStaffProfiles,
            long activeStaffAssignments,
            Map<String, Long> allocationsByStatus,
            long registeredGpsDevices,
            List<RouteUtilizationRow> routes
    ) {}

    private final OperationalAccessEvaluator accessEvaluator;
    private final TransportProviderRepository providerRepository;
    private final TransportVehicleRepository vehicleRepository;
    private final TransportStaffProfileRepository staffProfileRepository;
    private final TransportStaffAssignmentRepository staffAssignmentRepository;
    private final TransportRouteRepository routeRepository;
    private final TransportStudentAllocationRepository allocationRepository;
    private final TransportGpsDeviceRepository gpsDeviceRepository;

    @GetMapping("/operational-summary")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_REPORT_VIEW')")
    public ResponseEntity<TransportOperationalReport> operationalSummary() {
        UUID orgId = requireOrg();
        UUID branchId = requireBranch();
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_REPORT_VIEW");

        long providers = providerRepository.findByOrganizationIdOrderByNameAsc(orgId).size();
        List<TransportVehicle> vehicles = vehicleRepository
                .findByOrganizationIdAndHomeBranchIdOrderByRegistrationNumberAsc(orgId, branchId);
        Map<String, Long> vehiclesByStatus = vehicles.stream()
                .collect(Collectors.groupingBy(v -> v.getStatus().name(), TreeMap::new, Collectors.counting()));
        Map<String, Long> vehiclesByOwnership = vehicles.stream()
                .collect(Collectors.groupingBy(v -> v.getOwnershipType().name(), TreeMap::new, Collectors.counting()));

        long activeStaff = staffProfileRepository.findByOrganizationIdAndHomeBranchIdOrderByCreatedAtDesc(orgId, branchId)
                .stream().filter(s -> s.getStatus() == TransportStaffProfile.Status.ACTIVE).count();
        long activeAssignments = staffAssignmentRepository.findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(orgId, branchId)
                .stream().filter(a -> a.getStatus() == TransportStaffAssignment.Status.ACTIVE).count();

        List<TransportStudentAllocation> allocations = allocationRepository
                .findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId);
        Map<String, Long> allocByStatus = allocations.stream()
                .collect(Collectors.groupingBy(a -> a.getStatus().name(), TreeMap::new, Collectors.counting()));

        List<RouteUtilizationRow> routeRows = routeRepository.findByOrganizationIdAndBranchIdOrderByNameAsc(orgId, branchId)
                .stream().map(r -> {
                    long am = allocations.stream()
                            .filter(a -> a.getRouteId().equals(r.getId()) && a.getDirection() == TransportStudentAllocation.Direction.AM)
                            .filter(a -> a.getStatus() == TransportStudentAllocation.Status.APPROVED || a.getStatus() == TransportStudentAllocation.Status.ACTIVE)
                            .count();
                    long pm = allocations.stream()
                            .filter(a -> a.getRouteId().equals(r.getId()) && a.getDirection() == TransportStudentAllocation.Direction.PM)
                            .filter(a -> a.getStatus() == TransportStudentAllocation.Status.APPROVED || a.getStatus() == TransportStudentAllocation.Status.ACTIVE)
                            .count();
                    long pending = allocations.stream()
                            .filter(a -> a.getRouteId().equals(r.getId()) && a.getStatus() == TransportStudentAllocation.Status.PENDING_APPROVAL)
                            .count();
                    return new RouteUtilizationRow(r.getId(), r.getCode(), r.getName(), r.getSeatCapacity(), am, pm, pending);
                }).toList();

        long gpsDevices = gpsDeviceRepository.findByOrganizationIdOrderByLabelAsc(orgId).stream()
                .filter(d -> d.getBranchId() == null || branchId.equals(d.getBranchId())).count();

        return ResponseEntity.ok(new TransportOperationalReport(
                branchId, providers, vehiclesByStatus, vehiclesByOwnership,
                activeStaff, activeAssignments, allocByStatus, gpsDevices, routeRows
        ));
    }

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Organisation context is required");
        return orgId;
    }

    private UUID requireBranch() {
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Active branch context is required");
        return branchId;
    }
}
