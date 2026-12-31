package com.empuci.school_mgt_system.modules.hostel.controller;

import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.hostel.entity.*;
import com.empuci.school_mgt_system.modules.hostel.enums.BedStatus;
import com.empuci.school_mgt_system.modules.hostel.enums.BoardingAllocationStatus;
import com.empuci.school_mgt_system.modules.hostel.repository.*;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Phase G — Operational Hostel report endpoint (gated by HOSTEL_REPORT_VIEW).
 *
 * <p>Strictly residential: NEVER merges academic attendance or Gate movement, and NEVER
 * exposes restricted welfare/safeguarding records or dietary/allergy details.</p>
 */
@RestController
@RequestMapping("/hostel/reports")
@RequiredArgsConstructor
public class HostelReportController {

    public record BuildingOccupancyRow(UUID buildingId, String name, String code, long totalBeds, long occupiedBeds, long availableBeds, long maintenanceBeds) {}
    public record HostelOperationalReport(
            UUID branchId,
            LocalDate reportDate,
            long totalBuildings,
            long totalBeds,
            long occupiedBeds,
            long reservedBeds,
            long availableBeds,
            Map<String, Long> allocationsByStatus,
            Map<String, Long> rollCallSessionsByStatus,
            long mealEventsRecordedOnDate,
            List<BuildingOccupancyRow> buildings
    ) {}

    private final OperationalAccessEvaluator accessEvaluator;
    private final HostelBuildingRepository buildingRepository;
    private final HostelRoomRepository roomRepository;
    private final HostelBedRepository bedRepository;
    private final BoardingAllocationRepository allocationRepository;
    private final HostelRollCallSessionRepository rollCallSessionRepository;
    private final HostelMealAttendanceEventRepository mealAttendanceRepository;

    @GetMapping("/operational-summary")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_REPORT_VIEW')")
    public ResponseEntity<HostelOperationalReport> operationalSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        UUID orgId = requireOrg();
        UUID branchId = requireBranch();
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_REPORT_VIEW");
        LocalDate targetDate = date != null ? date : LocalDate.now();

        List<HostelBuilding> buildings = buildingRepository.findByOrganizationIdAndBranchIdOrderByNameAsc(orgId, branchId);
        List<HostelRoom> rooms = roomRepository.findByOrganizationIdAndBranchIdOrderByRoomNumberAsc(orgId, branchId);
        List<HostelBed> beds = bedRepository.findByOrganizationIdAndBranchId(orgId, branchId);
        Map<UUID, UUID> roomToBuilding = rooms.stream().collect(Collectors.toMap(HostelRoom::getId, HostelRoom::getBuildingId));

        long occupied = beds.stream().filter(b -> b.getStatus() == BedStatus.OCCUPIED).count();
        long reserved = beds.stream().filter(b -> b.getStatus() == BedStatus.RESERVED).count();
        long available = beds.stream().filter(b -> b.getStatus() == BedStatus.AVAILABLE).count();

        Map<UUID, List<HostelBed>> bedsByBuilding = beds.stream()
                .filter(b -> roomToBuilding.containsKey(b.getRoomId()))
                .collect(Collectors.groupingBy(b -> roomToBuilding.get(b.getRoomId())));

        List<BuildingOccupancyRow> buildingRows = buildings.stream().map(b -> {
            List<HostelBed> bb = bedsByBuilding.getOrDefault(b.getId(), List.of());
            return new BuildingOccupancyRow(
                    b.getId(), b.getName(), b.getCode(), bb.size(),
                    bb.stream().filter(x -> x.getStatus() == BedStatus.OCCUPIED).count(),
                    bb.stream().filter(x -> x.getStatus() == BedStatus.AVAILABLE).count(),
                    bb.stream().filter(x -> x.getStatus() == BedStatus.MAINTENANCE || x.getStatus() == BedStatus.OUT_OF_SERVICE).count()
            );
        }).toList();

        Map<String, Long> allocByStatus = allocationRepository
                .findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId).stream()
                .collect(Collectors.groupingBy(a -> a.getStatus().name(), TreeMap::new, Collectors.counting()));

        Map<String, Long> rollByStatus = rollCallSessionRepository
                .findByOrganizationIdAndBranchIdAndSessionDateOrderByCreatedAtDesc(orgId, branchId, targetDate).stream()
                .collect(Collectors.groupingBy(s -> s.getStatus().name(), TreeMap::new, Collectors.counting()));

        long mealEvents = mealAttendanceRepository
                .findByOrganizationIdAndBranchIdAndServiceDateOrderByRecordedAtDesc(orgId, branchId, targetDate).size();

        return ResponseEntity.ok(new HostelOperationalReport(
                branchId, targetDate, buildings.size(), beds.size(), occupied, reserved, available,
                allocByStatus, rollByStatus, mealEvents, buildingRows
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
