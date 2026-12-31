package com.empuci.school_mgt_system.modules.hostel.service;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.hostel.dto.HostelDtos.*;
import com.empuci.school_mgt_system.modules.hostel.entity.*;
import com.empuci.school_mgt_system.modules.hostel.enums.BedStatus;
import com.empuci.school_mgt_system.modules.hostel.enums.BoardingAllocationStatus;
import com.empuci.school_mgt_system.modules.hostel.enums.HostelGenderPolicy;
import com.empuci.school_mgt_system.modules.hostel.enums.RoomOperationalStatus;
import com.empuci.school_mgt_system.modules.hostel.repository.*;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HostelFacilityService {

    private static final List<BoardingAllocationStatus> OCCUPYING_STATUSES = List.of(
            BoardingAllocationStatus.APPROVED,
            BoardingAllocationStatus.SCHEDULED,
            BoardingAllocationStatus.ACTIVE
    );

    private final OperationalAccessEvaluator accessEvaluator;
    private final HostelBuildingRepository buildingRepository;
    private final HostelBlockRepository blockRepository;
    private final HostelFloorRepository floorRepository;
    private final HostelRoomRepository roomRepository;
    private final HostelBedRepository bedRepository;
    private final HostelStaffAssignmentRepository staffAssignmentRepository;
    private final BoardingAllocationRepository allocationRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public FacilityCapacitySummary summary(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_FACILITY_VIEW");
        List<HostelBuilding> buildings = buildingRepository.findByOrganizationIdAndBranchIdOrderByNameAsc(orgId, branchId);
        List<HostelRoom> rooms = roomRepository.findByOrganizationIdAndBranchIdOrderByRoomNumberAsc(orgId, branchId);
        List<HostelBed> beds = bedRepository.findByOrganizationIdAndBranchId(orgId, branchId);
        Map<UUID, HostelRoom> roomById = rooms.stream().collect(Collectors.toMap(HostelRoom::getId, r -> r));

        long usable = 0, occupied = 0, reserved = 0, available = 0, maintenance = 0, outOfService = 0;
        for (HostelBed bed : beds) {
            HostelRoom room = roomById.get(bed.getRoomId());
            boolean roomUsable = room != null && room.getOperationalStatus() == RoomOperationalStatus.ACTIVE;
            switch (bed.getStatus()) {
                case AVAILABLE -> { if (roomUsable) { usable++; available++; } }
                case OCCUPIED -> { if (roomUsable) { usable++; occupied++; } }
                case RESERVED -> { if (roomUsable) { usable++; reserved++; } }
                case MAINTENANCE -> maintenance++;
                case OUT_OF_SERVICE -> outOfService++;
            }
        }
        long activeAllocations = allocationRepository.countActiveByScope(orgId, branchId, OCCUPYING_STATUSES);
        return new FacilityCapacitySummary(
                branchId, buildings.size(), rooms.size(),
                beds.size(), usable, occupied, reserved, available, maintenance, outOfService,
                activeAllocations
        );
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<BuildingResponse> listBuildings(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_FACILITY_VIEW");
        List<HostelBuilding> buildings = buildingRepository.findByOrganizationIdAndBranchIdOrderByNameAsc(orgId, branchId);
        List<HostelRoom> rooms = roomRepository.findByOrganizationIdAndBranchIdOrderByRoomNumberAsc(orgId, branchId);
        List<HostelBed> beds = bedRepository.findByOrganizationIdAndBranchId(orgId, branchId);
        Map<UUID, HostelRoom> roomById = rooms.stream().collect(Collectors.toMap(HostelRoom::getId, r -> r));
        Map<UUID, List<HostelBed>> bedsByBuilding = beds.stream()
                .filter(b -> roomById.containsKey(b.getRoomId()))
                .collect(Collectors.groupingBy(b -> roomById.get(b.getRoomId()).getBuildingId()));
        return buildings.stream().map(b -> toBuildingResponse(b, bedsByBuilding.getOrDefault(b.getId(), List.of()), roomById)).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public BuildingResponse createBuilding(UUID orgId, UUID branchId, CreateBuildingRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_FACILITY_MANAGE", null, null, false);
        String code = request.code().trim().toUpperCase();
        if (buildingRepository.existsByOrganizationIdAndBranchIdAndCode(orgId, branchId, code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A hostel building with code " + code + " already exists in this branch");
        }
        validateDates(request.effectiveFrom(), request.effectiveTo());

        HostelBuilding saved = buildingRepository.saveAndFlush(HostelBuilding.builder()
                .organizationId(orgId)
                .branchId(branchId)
                .name(request.name().trim())
                .code(code)
                .genderPolicy(request.genderPolicy() == null ? HostelGenderPolicy.MIXED : request.genderPolicy())
                .categoryLabel(cleanOptional(request.categoryLabel()))
                .description(cleanOptional(request.description()))
                .accessibilityNotes(cleanOptional(request.accessibilityNotes()))
                .effectiveFrom(request.effectiveFrom() == null ? LocalDate.now() : request.effectiveFrom())
                .effectiveTo(request.effectiveTo())
                .active(true)
                .createdBy(actor.userId())
                .updatedBy(actor.userId())
                .build());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_BUILDING_CREATED", "HOSTEL_BUILDING", saved.getId(), "code=" + code);
        return toBuildingResponse(saved, List.of(), Map.of());
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public BuildingResponse updateBuilding(UUID orgId, UUID branchId, UUID buildingId, UpdateBuildingRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_FACILITY_MANAGE",
                ResourceType.HOSTEL_BUILDING, buildingId, false);
        HostelBuilding building = buildingRepository.findByIdAndOrganizationIdAndBranchId(buildingId, orgId, branchId)
                .orElseThrow(() -> notFound("Hostel building not found"));
        validateDates(
                request.effectiveFrom() == null ? building.getEffectiveFrom() : request.effectiveFrom(),
                request.effectiveTo()
        );
        building.setName(request.name().trim());
        if (request.genderPolicy() != null) building.setGenderPolicy(request.genderPolicy());
        building.setCategoryLabel(cleanOptional(request.categoryLabel()));
        building.setDescription(cleanOptional(request.description()));
        building.setAccessibilityNotes(cleanOptional(request.accessibilityNotes()));
        if (request.active() != null) building.setActive(request.active());
        if (request.effectiveFrom() != null) building.setEffectiveFrom(request.effectiveFrom());
        building.setEffectiveTo(request.effectiveTo());
        building.setUpdatedBy(actor.userId());
        buildingRepository.saveAndFlush(building);

        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_BUILDING_UPDATED", "HOSTEL_BUILDING", building.getId(), "active=" + building.getActive());
        List<HostelRoom> rooms = roomRepository.findByOrganizationIdAndBranchIdAndBuildingIdOrderByRoomNumberAsc(orgId, branchId, buildingId);
        Map<UUID, HostelRoom> roomById = rooms.stream().collect(Collectors.toMap(HostelRoom::getId, r -> r));
        List<HostelBed> beds = bedRepository.findByOrganizationIdAndBranchId(orgId, branchId).stream()
                .filter(b -> roomById.containsKey(b.getRoomId())).toList();
        return toBuildingResponse(building, beds, roomById);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<BlockResponse> listBlocks(UUID orgId, UUID branchId, UUID buildingId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_FACILITY_VIEW");
        requireBuilding(orgId, branchId, buildingId);
        return blockRepository.findByOrganizationIdAndBranchIdAndBuildingIdOrderByNameAsc(orgId, branchId, buildingId)
                .stream().map(this::toBlockResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public BlockResponse createBlock(UUID orgId, UUID branchId, CreateBlockRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_FACILITY_MANAGE",
                ResourceType.HOSTEL_BUILDING, request.buildingId(), false);
        requireBuilding(orgId, branchId, request.buildingId());
        String code = request.code().trim().toUpperCase();
        if (blockRepository.existsByOrganizationIdAndBranchIdAndBuildingIdAndCode(orgId, branchId, request.buildingId(), code)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Block code already exists in this building");
        }
        HostelBlock saved = blockRepository.saveAndFlush(HostelBlock.builder()
                .organizationId(orgId).branchId(branchId).buildingId(request.buildingId())
                .name(request.name().trim()).code(code).description(cleanOptional(request.description()))
                .active(true).build());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_BLOCK_CREATED", "HOSTEL_BLOCK", saved.getId(), "buildingId=" + request.buildingId() + "; code=" + code);
        return toBlockResponse(saved);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<FloorResponse> listFloors(UUID orgId, UUID branchId, UUID blockId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_FACILITY_VIEW");
        requireBlock(orgId, branchId, blockId);
        return floorRepository.findByOrganizationIdAndBranchIdAndBlockIdOrderByFloorNumberAsc(orgId, branchId, blockId)
                .stream().map(this::toFloorResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public FloorResponse createFloor(UUID orgId, UUID branchId, CreateFloorRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_FACILITY_MANAGE", null, null, false);
        requireBlock(orgId, branchId, request.blockId());
        if (floorRepository.existsByOrganizationIdAndBranchIdAndBlockIdAndFloorNumber(
                orgId, branchId, request.blockId(), request.floorNumber())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Floor number already exists in this block");
        }
        HostelFloor saved = floorRepository.saveAndFlush(HostelFloor.builder()
                .organizationId(orgId).branchId(branchId).blockId(request.blockId())
                .name(request.name().trim()).floorNumber(request.floorNumber()).active(true).build());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_FLOOR_CREATED", "HOSTEL_FLOOR", saved.getId(), "blockId=" + request.blockId() + "; floor=" + request.floorNumber());
        return toFloorResponse(saved);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<RoomResponse> listRooms(UUID orgId, UUID branchId, UUID buildingId, UUID floorId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_FACILITY_VIEW");
        List<HostelRoom> rooms;
        if (floorId != null) {
            rooms = roomRepository.findByOrganizationIdAndBranchIdAndFloorIdOrderByRoomNumberAsc(orgId, branchId, floorId);
        } else if (buildingId != null) {
            rooms = roomRepository.findByOrganizationIdAndBranchIdAndBuildingIdOrderByRoomNumberAsc(orgId, branchId, buildingId);
        } else {
            rooms = roomRepository.findByOrganizationIdAndBranchIdOrderByRoomNumberAsc(orgId, branchId);
        }
        Map<UUID, List<HostelBed>> bedsByRoom = bedRepository.findByOrganizationIdAndBranchId(orgId, branchId)
                .stream().collect(Collectors.groupingBy(HostelBed::getRoomId));
        return rooms.stream().map(r -> toRoomResponse(r, bedsByRoom.getOrDefault(r.getId(), List.of()))).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RoomResponse createRoom(UUID orgId, UUID branchId, CreateRoomRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_FACILITY_MANAGE", null, null, false);
        HostelFloor floor = requireFloor(orgId, branchId, request.floorId());
        HostelBlock block = requireBlock(orgId, branchId, floor.getBlockId());
        String roomNumber = request.roomNumber().trim().toUpperCase();
        if (roomRepository.existsByOrganizationIdAndBranchIdAndFloorIdAndRoomNumber(orgId, branchId, floor.getId(), roomNumber)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Room number already exists on this floor");
        }
        HostelRoom saved = roomRepository.saveAndFlush(HostelRoom.builder()
                .organizationId(orgId).branchId(branchId)
                .buildingId(block.getBuildingId()).blockId(block.getId()).floorId(floor.getId())
                .roomNumber(roomNumber)
                .roomType(request.roomType() == null || request.roomType().isBlank() ? "DORMITORY" : request.roomType().trim().toUpperCase())
                .genderPolicy(request.genderPolicy())
                .declaredCapacity(request.declaredCapacity() == null ? 0 : request.declaredCapacity())
                .accessible(Boolean.TRUE.equals(request.accessible()))
                .operationalStatus(RoomOperationalStatus.ACTIVE)
                .notes(cleanOptional(request.notes()))
                .build());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_ROOM_CREATED", "HOSTEL_ROOM", saved.getId(), "roomNumber=" + roomNumber);
        return toRoomResponse(saved, List.of());
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RoomResponse updateRoomStatus(UUID orgId, UUID branchId, UUID roomId, UpdateRoomStatusRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_FACILITY_MANAGE",
                ResourceType.HOSTEL_ROOM, roomId, false);
        HostelRoom room = roomRepository.findByIdAndOrganizationIdAndBranchId(roomId, orgId, branchId)
                .orElseThrow(() -> notFound("Hostel room not found"));
        List<HostelBed> beds = bedRepository.findByOrganizationIdAndBranchIdAndRoomIdOrderByBedCodeAsc(orgId, branchId, roomId);
        if (request.operationalStatus() != RoomOperationalStatus.ACTIVE) {
            boolean hasOccupiedOrReserved = beds.stream()
                    .anyMatch(b -> b.getStatus() == BedStatus.OCCUPIED || b.getStatus() == BedStatus.RESERVED);
            if (hasOccupiedOrReserved) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Cannot mark room unavailable while beds are occupied or reserved. Transfer or end allocations first.");
            }
        }
        RoomOperationalStatus previous = room.getOperationalStatus();
        room.setOperationalStatus(request.operationalStatus());
        room.setNotes(cleanOptional(request.notes()));
        roomRepository.saveAndFlush(room);
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_ROOM_STATUS_UPDATED", "HOSTEL_ROOM", room.getId(),
                "from=" + previous + "; to=" + request.operationalStatus());
        return toRoomResponse(room, beds);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<BedResponse> listBeds(UUID orgId, UUID branchId, UUID roomId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_FACILITY_VIEW");
        requireRoom(orgId, branchId, roomId);
        return bedRepository.findByOrganizationIdAndBranchIdAndRoomIdOrderByBedCodeAsc(orgId, branchId, roomId)
                .stream().map(this::toBedResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public BedResponse createBed(UUID orgId, UUID branchId, CreateBedRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_FACILITY_MANAGE",
                ResourceType.HOSTEL_ROOM, request.roomId(), false);
        requireRoom(orgId, branchId, request.roomId());
        String bedCode = request.bedCode().trim().toUpperCase();
        if (bedRepository.existsByOrganizationIdAndBranchIdAndRoomIdAndBedCode(orgId, branchId, request.roomId(), bedCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bed code already exists in this room");
        }
        HostelBed saved = bedRepository.saveAndFlush(HostelBed.builder()
                .organizationId(orgId).branchId(branchId).roomId(request.roomId())
                .bedCode(bedCode).bedLabel(cleanOptional(request.bedLabel()))
                .status(BedStatus.AVAILABLE).accessible(Boolean.TRUE.equals(request.accessible()))
                .notes(cleanOptional(request.notes())).build());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_BED_CREATED", "HOSTEL_BED", saved.getId(), "roomId=" + request.roomId() + "; bedCode=" + bedCode);
        return toBedResponse(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public BedResponse updateBedStatus(UUID orgId, UUID branchId, UUID bedId, UpdateBedStatusRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_FACILITY_MANAGE", null, null, false);
        HostelBed bed = bedRepository.findByIdForUpdate(bedId, orgId, branchId)
                .orElseThrow(() -> notFound("Hostel bed not found"));
        BedStatus next = request.status();
        if (next == BedStatus.OCCUPIED || next == BedStatus.RESERVED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "OCCUPIED and RESERVED bed states are managed exclusively by boarding allocations.");
        }
        if (bed.getStatus() == BedStatus.OCCUPIED || bed.getStatus() == BedStatus.RESERVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot manually change status of an occupied or reserved bed. Transfer or end the allocation first.");
        }
        BedStatus previous = bed.getStatus();
        bed.setStatus(next);
        bed.setNotes(cleanOptional(request.notes()));
        bedRepository.saveAndFlush(bed);
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_BED_STATUS_UPDATED", "HOSTEL_BED", bed.getId(),
                "from=" + previous + "; to=" + next);
        return toBedResponse(bed);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<StaffAssignmentResponse> listStaffAssignments(UUID orgId, UUID branchId, UUID buildingId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_FACILITY_VIEW");
        List<HostelStaffAssignment> rows = buildingId == null
                ? staffAssignmentRepository.findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(orgId, branchId)
                : staffAssignmentRepository.findByOrganizationIdAndBranchIdAndBuildingIdOrderByEffectiveFromDesc(orgId, branchId, buildingId);
        return rows.stream().map(a -> {
            String userName = userRepository.findByIdAndOrganizationId(a.getUserId(), orgId)
                    .map(u -> (u.getFirstName() + " " + u.getLastName()).trim())
                    .orElse("Unknown user");
            return new StaffAssignmentResponse(
                    a.getId(), a.getUserId(), userName, a.getBuildingId(), a.getBlockId(),
                    a.getRoleLabel(), a.getEffectiveFrom(), a.getEffectiveTo(),
                    Boolean.TRUE.equals(a.getActive()), a.getNotes());
        }).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public StaffAssignmentResponse assignStaff(UUID orgId, UUID branchId, CreateStaffAssignmentRequest request) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_FACILITY_MANAGE", null, null, false);
        validateDates(request.effectiveFrom(), request.effectiveTo());
        requireBuilding(orgId, branchId, request.buildingId());
        if (request.blockId() != null) {
            HostelBlock block = requireBlock(orgId, branchId, request.blockId());
            if (!block.getBuildingId().equals(request.buildingId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Block does not belong to the specified building");
            }
        }
        User assignee = userRepository.findByIdAndOrganizationId(request.userId(), orgId)
                .filter(u -> Boolean.TRUE.equals(u.getIsActive()) && !Boolean.TRUE.equals(u.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Active staff user not found in organisation"));

        HostelStaffAssignment saved;
        try {
            saved = staffAssignmentRepository.saveAndFlush(HostelStaffAssignment.builder()
                    .organizationId(orgId).branchId(branchId)
                    .userId(assignee.getId()).buildingId(request.buildingId()).blockId(request.blockId())
                    .roleLabel(request.roleLabel())
                    .effectiveFrom(request.effectiveFrom()).effectiveTo(request.effectiveTo())
                    .active(true).assignedBy(actor.userId()).notes(cleanOptional(request.notes()))
                    .build());
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Overlapping supervisor assignment already exists for this staff member and scope.");
        }
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_SUPERVISOR_ASSIGNED", "HOSTEL_STAFF_ASSIGNMENT", saved.getId(),
                "userId=" + assignee.getId() + "; buildingId=" + request.buildingId() + "; role=" + request.roleLabel());
        return new StaffAssignmentResponse(
                saved.getId(), assignee.getId(), (assignee.getFirstName() + " " + assignee.getLastName()).trim(),
                saved.getBuildingId(), saved.getBlockId(), saved.getRoleLabel(),
                saved.getEffectiveFrom(), saved.getEffectiveTo(), true, saved.getNotes());
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public void deactivateStaffAssignment(UUID orgId, UUID branchId, UUID assignmentId) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.HOSTEL, "HOSTEL_FACILITY_MANAGE", null, null, false);
        HostelStaffAssignment assignment = staffAssignmentRepository
                .findByIdAndOrganizationIdAndBranchId(assignmentId, orgId, branchId)
                .orElseThrow(() -> notFound("Supervisor assignment not found"));
        assignment.setActive(false);
        if (assignment.getEffectiveTo() == null || assignment.getEffectiveTo().isAfter(LocalDate.now())) {
            assignment.setEffectiveTo(LocalDate.now());
        }
        staffAssignmentRepository.saveAndFlush(assignment);
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "HOSTEL_SUPERVISOR_ENDED", "HOSTEL_STAFF_ASSIGNMENT", assignment.getId(),
                "userId=" + assignment.getUserId() + "; buildingId=" + assignment.getBuildingId());
    }

    private HostelBuilding requireBuilding(UUID orgId, UUID branchId, UUID id) {
        return buildingRepository.findByIdAndOrganizationIdAndBranchId(id, orgId, branchId)
                .orElseThrow(() -> notFound("Hostel building not found"));
    }

    private HostelBlock requireBlock(UUID orgId, UUID branchId, UUID id) {
        return blockRepository.findByIdAndOrganizationIdAndBranchId(id, orgId, branchId)
                .orElseThrow(() -> notFound("Hostel block not found"));
    }

    private HostelFloor requireFloor(UUID orgId, UUID branchId, UUID id) {
        return floorRepository.findByIdAndOrganizationIdAndBranchId(id, orgId, branchId)
                .orElseThrow(() -> notFound("Hostel floor not found"));
    }

    private HostelRoom requireRoom(UUID orgId, UUID branchId, UUID id) {
        return roomRepository.findByIdAndOrganizationIdAndBranchId(id, orgId, branchId)
                .orElseThrow(() -> notFound("Hostel room not found"));
    }

    private BuildingResponse toBuildingResponse(HostelBuilding b, List<HostelBed> beds, Map<UUID, HostelRoom> roomById) {
        long usable = 0, occupied = 0, reserved = 0, available = 0;
        for (HostelBed bed : beds) {
            HostelRoom room = roomById.get(bed.getRoomId());
            if (room == null || room.getOperationalStatus() != RoomOperationalStatus.ACTIVE) continue;
            if (bed.getStatus() == BedStatus.AVAILABLE) { usable++; available++; }
            else if (bed.getStatus() == BedStatus.OCCUPIED) { usable++; occupied++; }
            else if (bed.getStatus() == BedStatus.RESERVED) { usable++; reserved++; }
        }
        return new BuildingResponse(
                b.getId(), b.getBranchId(), b.getName(), b.getCode(), b.getGenderPolicy(),
                b.getCategoryLabel(), b.getDescription(), b.getAccessibilityNotes(), Boolean.TRUE.equals(b.getActive()),
                b.getEffectiveFrom(), b.getEffectiveTo(),
                beds.size(), usable, occupied, reserved, available
        );
    }

    private BlockResponse toBlockResponse(HostelBlock b) {
        return new BlockResponse(b.getId(), b.getBuildingId(), b.getName(), b.getCode(), b.getDescription(), Boolean.TRUE.equals(b.getActive()));
    }

    private FloorResponse toFloorResponse(HostelFloor f) {
        return new FloorResponse(f.getId(), f.getBlockId(), f.getName(), f.getFloorNumber(), Boolean.TRUE.equals(f.getActive()));
    }

    private RoomResponse toRoomResponse(HostelRoom r, List<HostelBed> beds) {
        boolean roomUsable = r.getOperationalStatus() == RoomOperationalStatus.ACTIVE;
        long usable = 0, occupied = 0, reserved = 0, available = 0;
        if (roomUsable) {
            for (HostelBed b : beds) {
                if (b.getStatus() == BedStatus.AVAILABLE) { usable++; available++; }
                else if (b.getStatus() == BedStatus.OCCUPIED) { usable++; occupied++; }
                else if (b.getStatus() == BedStatus.RESERVED) { usable++; reserved++; }
            }
        }
        return new RoomResponse(
                r.getId(), r.getBuildingId(), r.getBlockId(), r.getFloorId(), r.getRoomNumber(), r.getRoomType(),
                r.getGenderPolicy(), r.getDeclaredCapacity(), Boolean.TRUE.equals(r.getAccessible()),
                r.getOperationalStatus(), r.getNotes(),
                beds.size(), usable, occupied, reserved, available
        );
    }

    private BedResponse toBedResponse(HostelBed b) {
        return new BedResponse(b.getId(), b.getRoomId(), b.getBedCode(), b.getBedLabel(),
                b.getStatus(), Boolean.TRUE.equals(b.getAccessible()), b.getNotes(),
                b.getVersion() == null ? 0L : b.getVersion());
    }

    private static void validateDates(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Effective start date cannot be after end date");
        }
    }

    private static String cleanOptional(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }

    private static ResponseStatusException notFound(String msg) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, msg);
    }
}
