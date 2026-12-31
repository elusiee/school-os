package com.empuci.school_mgt_system.modules.hostel.controller;

import com.empuci.school_mgt_system.modules.hostel.dto.HostelDtos.*;
import com.empuci.school_mgt_system.modules.hostel.service.HostelFacilityService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * Hostel H1 facility hierarchy and supervisor assignments.
 * Mounted under /{schoolSlug}/api/v1/hostel via WebConfig.
 */
@RestController
@RequestMapping("/hostel")
@RequiredArgsConstructor
public class HostelFacilityController {

    private final HostelFacilityService facilityService;

    @GetMapping("/summary")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_VIEW')")
    public ResponseEntity<FacilityCapacitySummary> summary() {
        return ResponseEntity.ok(facilityService.summary(requireOrg(), requireBranch()));
    }

    @GetMapping("/buildings")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_VIEW')")
    public ResponseEntity<List<BuildingResponse>> listBuildings() {
        return ResponseEntity.ok(facilityService.listBuildings(requireOrg(), requireBranch()));
    }

    @PostMapping("/buildings")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_MANAGE')")
    public ResponseEntity<BuildingResponse> createBuilding(@Valid @RequestBody CreateBuildingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(facilityService.createBuilding(requireOrg(), requireBranch(), request));
    }

    @PutMapping("/buildings/{buildingId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_MANAGE')")
    public ResponseEntity<BuildingResponse> updateBuilding(
            @PathVariable UUID buildingId, @Valid @RequestBody UpdateBuildingRequest request) {
        return ResponseEntity.ok(facilityService.updateBuilding(requireOrg(), requireBranch(), buildingId, request));
    }

    @GetMapping("/buildings/{buildingId}/blocks")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_VIEW')")
    public ResponseEntity<List<BlockResponse>> listBlocks(@PathVariable UUID buildingId) {
        return ResponseEntity.ok(facilityService.listBlocks(requireOrg(), requireBranch(), buildingId));
    }

    @PostMapping("/blocks")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_MANAGE')")
    public ResponseEntity<BlockResponse> createBlock(@Valid @RequestBody CreateBlockRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(facilityService.createBlock(requireOrg(), requireBranch(), request));
    }

    @GetMapping("/blocks/{blockId}/floors")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_VIEW')")
    public ResponseEntity<List<FloorResponse>> listFloors(@PathVariable UUID blockId) {
        return ResponseEntity.ok(facilityService.listFloors(requireOrg(), requireBranch(), blockId));
    }

    @PostMapping("/floors")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_MANAGE')")
    public ResponseEntity<FloorResponse> createFloor(@Valid @RequestBody CreateFloorRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(facilityService.createFloor(requireOrg(), requireBranch(), request));
    }

    @GetMapping("/rooms")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_VIEW')")
    public ResponseEntity<List<RoomResponse>> listRooms(
            @RequestParam(required = false) UUID buildingId,
            @RequestParam(required = false) UUID floorId) {
        return ResponseEntity.ok(facilityService.listRooms(requireOrg(), requireBranch(), buildingId, floorId));
    }

    @PostMapping("/rooms")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_MANAGE')")
    public ResponseEntity<RoomResponse> createRoom(@Valid @RequestBody CreateRoomRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(facilityService.createRoom(requireOrg(), requireBranch(), request));
    }

    @PatchMapping("/rooms/{roomId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_MANAGE')")
    public ResponseEntity<RoomResponse> updateRoomStatus(
            @PathVariable UUID roomId, @Valid @RequestBody UpdateRoomStatusRequest request) {
        return ResponseEntity.ok(facilityService.updateRoomStatus(requireOrg(), requireBranch(), roomId, request));
    }

    @GetMapping("/rooms/{roomId}/beds")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_VIEW')")
    public ResponseEntity<List<BedResponse>> listBeds(@PathVariable UUID roomId) {
        return ResponseEntity.ok(facilityService.listBeds(requireOrg(), requireBranch(), roomId));
    }

    @PostMapping("/beds")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_MANAGE')")
    public ResponseEntity<BedResponse> createBed(@Valid @RequestBody CreateBedRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(facilityService.createBed(requireOrg(), requireBranch(), request));
    }

    @PatchMapping("/beds/{bedId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_MANAGE')")
    public ResponseEntity<BedResponse> updateBedStatus(
            @PathVariable UUID bedId, @Valid @RequestBody UpdateBedStatusRequest request) {
        return ResponseEntity.ok(facilityService.updateBedStatus(requireOrg(), requireBranch(), bedId, request));
    }

    @GetMapping("/supervisors")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_VIEW')")
    public ResponseEntity<List<StaffAssignmentResponse>> listSupervisors(
            @RequestParam(required = false) UUID buildingId) {
        return ResponseEntity.ok(facilityService.listStaffAssignments(requireOrg(), requireBranch(), buildingId));
    }

    @PostMapping("/supervisors")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_MANAGE')")
    public ResponseEntity<StaffAssignmentResponse> assignSupervisor(
            @Valid @RequestBody CreateStaffAssignmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(facilityService.assignStaff(requireOrg(), requireBranch(), request));
    }

    @PostMapping("/supervisors/{assignmentId}/deactivate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'HOSTEL_FACILITY_MANAGE')")
    public ResponseEntity<Void> deactivateSupervisor(@PathVariable UUID assignmentId) {
        facilityService.deactivateStaffAssignment(requireOrg(), requireBranch(), assignmentId);
        return ResponseEntity.noContent().build();
    }

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        return orgId;
    }

    private UUID requireBranch() {
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "X-Active-Branch header is required");
        return branchId;
    }
}
