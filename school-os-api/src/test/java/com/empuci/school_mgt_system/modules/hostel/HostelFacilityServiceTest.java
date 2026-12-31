package com.empuci.school_mgt_system.modules.hostel;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.hostel.dto.HostelDtos.*;
import com.empuci.school_mgt_system.modules.hostel.entity.*;
import com.empuci.school_mgt_system.modules.hostel.enums.*;
import com.empuci.school_mgt_system.modules.hostel.repository.*;
import com.empuci.school_mgt_system.modules.hostel.service.HostelFacilityService;
import com.empuci.school_mgt_system.modules.hostel.service.HostelWindDownChecker;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

class HostelFacilityServiceTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final UUID buildingId = UUID.randomUUID();
    private final UUID activeRoomId = UUID.randomUUID();
    private final UUID maintRoomId = UUID.randomUUID();

    private OperationalAccessEvaluator accessEvaluator;
    private HostelBuildingRepository buildingRepo;
    private HostelBlockRepository blockRepo;
    private HostelFloorRepository floorRepo;
    private HostelRoomRepository roomRepo;
    private HostelBedRepository bedRepo;
    private HostelStaffAssignmentRepository staffRepo;
    private BoardingAllocationRepository allocRepo;
    private UserRepository userRepo;
    private AuditService auditService;
    private HostelFacilityService service;

    @BeforeEach
    void setUp() {
        accessEvaluator = mock(OperationalAccessEvaluator.class);
        buildingRepo = mock(HostelBuildingRepository.class);
        blockRepo = mock(HostelBlockRepository.class);
        floorRepo = mock(HostelFloorRepository.class);
        roomRepo = mock(HostelRoomRepository.class);
        bedRepo = mock(HostelBedRepository.class);
        staffRepo = mock(HostelStaffAssignmentRepository.class);
        allocRepo = mock(BoardingAllocationRepository.class);
        userRepo = mock(UserRepository.class);
        auditService = mock(AuditService.class);

        AuthenticatedUser actor = new AuthenticatedUser(actorId, orgId, "admin@school.test");
        when(accessEvaluator.requireHistoricalRead(eq(orgId), eq(branchId), anyString())).thenReturn(actor);
        when(accessEvaluator.requireOperationalWrite(
                eq(orgId), eq(branchId), eq(ManagedModule.HOSTEL), anyString(), isNull(), isNull(), eq(false)))
                .thenReturn(actor);

        service = new HostelFacilityService(
                accessEvaluator, buildingRepo, blockRepo, floorRepo, roomRepo, bedRepo,
                staffRepo, allocRepo, userRepo, auditService);
    }

    @Test
    void summaryDerivesUsableCapacityFromUsableBedsInActiveRoomsOnly() {
        when(buildingRepo.findByOrganizationIdAndBranchIdOrderByNameAsc(orgId, branchId))
                .thenReturn(List.of(HostelBuilding.builder().id(buildingId).organizationId(orgId).branchId(branchId).name("Hall A").build()));
        when(roomRepo.findByOrganizationIdAndBranchIdOrderByRoomNumberAsc(orgId, branchId))
                .thenReturn(List.of(
                        HostelRoom.builder().id(activeRoomId).buildingId(buildingId).operationalStatus(RoomOperationalStatus.ACTIVE).build(),
                        HostelRoom.builder().id(maintRoomId).buildingId(buildingId).operationalStatus(RoomOperationalStatus.MAINTENANCE).build()));
        when(bedRepo.findByOrganizationIdAndBranchId(orgId, branchId))
                .thenReturn(List.of(
                        HostelBed.builder().id(UUID.randomUUID()).roomId(activeRoomId).status(BedStatus.AVAILABLE).build(),
                        HostelBed.builder().id(UUID.randomUUID()).roomId(activeRoomId).status(BedStatus.OCCUPIED).build(),
                        HostelBed.builder().id(UUID.randomUUID()).roomId(activeRoomId).status(BedStatus.RESERVED).build(),
                        HostelBed.builder().id(UUID.randomUUID()).roomId(activeRoomId).status(BedStatus.MAINTENANCE).build(),
                        HostelBed.builder().id(UUID.randomUUID()).roomId(activeRoomId).status(BedStatus.OUT_OF_SERVICE).build(),
                        // Available bed inside a MAINTENANCE room MUST NOT count as usable capacity!
                        HostelBed.builder().id(UUID.randomUUID()).roomId(maintRoomId).status(BedStatus.AVAILABLE).build()
                ));
        when(allocRepo.countActiveByScope(eq(orgId), eq(branchId), any())).thenReturn(2L);

        FacilityCapacitySummary summary = service.summary(orgId, branchId);
        assertThat(summary.totalBeds()).isEqualTo(6);
        assertThat(summary.usableBeds()).isEqualTo(3);
        assertThat(summary.availableBeds()).isEqualTo(1);
        assertThat(summary.occupiedBeds()).isEqualTo(1);
        assertThat(summary.reservedBeds()).isEqualTo(1);
        assertThat(summary.maintenanceBeds()).isEqualTo(1);
        assertThat(summary.outOfServiceBeds()).isEqualTo(1);
        assertThat(summary.activeAllocations()).isEqualTo(2);
    }

    @Test
    void blocksManualOccupiedOrReservedBedStatusAndRoomDeactivationWhileOccupied() {
        UUID bedId = UUID.randomUUID();
        when(bedRepo.findByIdForUpdate(bedId, orgId, branchId))
                .thenReturn(Optional.of(HostelBed.builder().id(bedId).roomId(activeRoomId).status(BedStatus.AVAILABLE).build()));

        assertThatThrownBy(() -> service.updateBedStatus(orgId, branchId, bedId,
                new UpdateBedStatusRequest(BedStatus.OCCUPIED, null)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("exclusively by boarding allocations");

        when(bedRepo.findByIdForUpdate(bedId, orgId, branchId))
                .thenReturn(Optional.of(HostelBed.builder().id(bedId).roomId(activeRoomId).status(BedStatus.OCCUPIED).build()));
        assertThatThrownBy(() -> service.updateBedStatus(orgId, branchId, bedId,
                new UpdateBedStatusRequest(BedStatus.MAINTENANCE, "broken frame")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("occupied or reserved");

        when(roomRepo.findByIdAndOrganizationIdAndBranchId(activeRoomId, orgId, branchId))
                .thenReturn(Optional.of(HostelRoom.builder().id(activeRoomId).operationalStatus(RoomOperationalStatus.ACTIVE).build()));
        when(bedRepo.findByOrganizationIdAndBranchIdAndRoomIdOrderByBedCodeAsc(orgId, branchId, activeRoomId))
                .thenReturn(List.of(HostelBed.builder().id(bedId).status(BedStatus.OCCUPIED).build()));
        assertThatThrownBy(() -> service.updateRoomStatus(orgId, branchId, activeRoomId,
                new UpdateRoomStatusRequest(RoomOperationalStatus.OUT_OF_SERVICE, "leak")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("occupied or reserved");
    }

    @Test
    void rejectsInactiveUserForSupervisorAssignmentAndReportsWindDownBlockers() {
        UUID inactiveUser = UUID.randomUUID();
        when(buildingRepo.findByIdAndOrganizationIdAndBranchId(buildingId, orgId, branchId))
                .thenReturn(Optional.of(HostelBuilding.builder().id(buildingId).build()));
        when(userRepo.findByIdAndOrganizationId(inactiveUser, orgId))
                .thenReturn(Optional.of(User.builder().id(inactiveUser).isActive(false).isArchived(false).build()));

        assertThatThrownBy(() -> service.assignStaff(orgId, branchId, new CreateStaffAssignmentRequest(
                inactiveUser, buildingId, null, HostelStaffRoleLabel.WARDEN,
                LocalDate.now(), null, null)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Active staff user not found");

        when(allocRepo.countActiveByScope(eq(orgId), eq(branchId), any())).thenReturn(4L);
        HostelWindDownChecker checker = new HostelWindDownChecker(allocRepo);
        assertThat(checker.module()).isEqualTo(ManagedModule.HOSTEL);
        assertThat(checker.activeBlockers(orgId, branchId)).containsEntry("activeOrScheduledAllocations", 4L);
    }
}
