package com.empuci.school_mgt_system.modules.hostel;

import com.empuci.school_mgt_system.common.idempotency.DomainIdempotencyOperation;
import com.empuci.school_mgt_system.common.idempotency.DomainIdempotencyService;
import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutboxService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.hostel.dto.HostelDtos.*;
import com.empuci.school_mgt_system.modules.hostel.entity.*;
import com.empuci.school_mgt_system.modules.hostel.enums.*;
import com.empuci.school_mgt_system.modules.hostel.repository.*;
import com.empuci.school_mgt_system.modules.hostel.service.BoardingAllocationService;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

class BoardingAllocationServiceTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();
    private final UUID buildingId = UUID.randomUUID();
    private final UUID roomId = UUID.randomUUID();
    private final UUID bedAId = UUID.randomUUID();
    private final UUID bedBId = UUID.randomUUID();

    private OperationalAccessEvaluator accessEvaluator;
    private BoardingCategoryRepository categoryRepo;
    private BoardingAllocationRepository allocRepo;
    private BoardingAllocationHistoryRepository historyRepo;
    private BoardingTransferRepository transferRepo;
    private HostelRoomRepository roomRepo;
    private HostelBedRepository bedRepo;
    private StudentProfileRepository studentRepo;
    private AuditService auditService;
    private DomainIdempotencyService idempotencyService;
    private DomainEventOutboxService outboxService;
    private BoardingAllocationService service;

    @BeforeEach
    void setUp() {
        accessEvaluator = mock(OperationalAccessEvaluator.class);
        categoryRepo = mock(BoardingCategoryRepository.class);
        allocRepo = mock(BoardingAllocationRepository.class);
        historyRepo = mock(BoardingAllocationHistoryRepository.class);
        transferRepo = mock(BoardingTransferRepository.class);
        HostelBuildingRepository buildingRepo = mock(HostelBuildingRepository.class);
        roomRepo = mock(HostelRoomRepository.class);
        bedRepo = mock(HostelBedRepository.class);
        studentRepo = mock(StudentProfileRepository.class);
        auditService = mock(AuditService.class);
        idempotencyService = mock(DomainIdempotencyService.class);
        outboxService = mock(DomainEventOutboxService.class);

        AuthenticatedUser actor = new AuthenticatedUser(actorId, orgId, "warden@school.test");
        when(accessEvaluator.requireOperationalWrite(
                eq(orgId), eq(branchId), eq(ManagedModule.HOSTEL), anyString(), isNull(), isNull(), eq(false)))
                .thenReturn(actor);
        when(studentRepo.findByIdAndBranchIdAndOrganizationId(studentId, branchId, orgId))
                .thenReturn(Optional.of(StudentProfile.builder()
                        .id(studentId).firstName("Amara").lastName("Obi").admissionNumber("ADM-101")
                        .enrollmentStatus(EnrollmentStatus.ACTIVE).isArchived(false).build()));
        when(buildingRepo.findByIdAndOrganizationIdAndBranchId(buildingId, orgId, branchId))
                .thenReturn(Optional.of(HostelBuilding.builder().id(buildingId).name("Hall A").build()));
        when(roomRepo.findByIdAndOrganizationIdAndBranchId(roomId, orgId, branchId))
                .thenReturn(Optional.of(HostelRoom.builder().id(roomId).buildingId(buildingId).roomNumber("101")
                        .operationalStatus(RoomOperationalStatus.ACTIVE).build()));
        when(allocRepo.saveAndFlush(any())).thenAnswer(i -> {
            BoardingAllocation a = i.getArgument(0);
            if (a.getId() == null) a.setId(UUID.randomUUID());
            return a;
        });
        when(historyRepo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(transferRepo.saveAndFlush(any())).thenAnswer(i -> {
            BoardingTransfer t = i.getArgument(0);
            if (t.getId() == null) t.setId(UUID.randomUUID());
            return t;
        });

        service = new BoardingAllocationService(
                accessEvaluator, categoryRepo, allocRepo, historyRepo, transferRepo,
                buildingRepo, roomRepo, bedRepo, studentRepo,
                mock(AcademicSessionRepository.class), mock(TermRepository.class),
                auditService, idempotencyService, outboxService);
    }

    @Test
    void enforcesTemporaryCategoryEndDateAndBlocksMaintenanceBed() {
        when(categoryRepo.findByIdAndOrganizationId(categoryId, orgId))
                .thenReturn(Optional.of(BoardingCategory.builder()
                        .id(categoryId).organizationId(orgId).code("TEMP_SHORT").name("Short Temporary")
                        .categoryType(BoardingCategoryType.TEMPORARY)
                        .requiresGuardianAuthorisation(true).requiresPlannedEndDate(true)
                        .maxDurationDays(14).active(true).build()));
        when(bedRepo.findByIdForUpdate(bedAId, orgId, branchId))
                .thenReturn(Optional.of(HostelBed.builder().id(bedAId).roomId(roomId).status(BedStatus.AVAILABLE).build()));

        // Missing planned end date
        assertThatThrownBy(() -> service.createAllocation(orgId, branchId, new CreateAllocationRequest(
                studentId, categoryId, bedAId, null, null, LocalDate.now(), null, true, "short stay"), null))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("planned end date is required");

        // Exceeds max duration
        assertThatThrownBy(() -> service.createAllocation(orgId, branchId, new CreateAllocationRequest(
                studentId, categoryId, bedAId, null, null, LocalDate.now(), LocalDate.now().plusDays(20), true, "too long"), null))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("exceeds maximum 14 days");

        // Bed under maintenance
        when(bedRepo.findByIdForUpdate(bedAId, orgId, branchId))
                .thenReturn(Optional.of(HostelBed.builder().id(bedAId).roomId(roomId).status(BedStatus.MAINTENANCE).build()));
        assertThatThrownBy(() -> service.createAllocation(orgId, branchId, new CreateAllocationRequest(
                studentId, categoryId, bedAId, null, null, LocalDate.now(), LocalDate.now().plusDays(7), true, "stay"), null))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("MAINTENANCE");
    }

    @Test
    void approvalBlocksWithoutGuardianAuthAndDetectsBedOrStudentOverlap() {
        UUID allocId = UUID.randomUUID();
        BoardingAllocation pending = BoardingAllocation.builder()
                .id(allocId).organizationId(orgId).branchId(branchId)
                .studentProfileId(studentId).boardingCategoryId(categoryId)
                .buildingId(buildingId).roomId(roomId).bedId(bedAId)
                .effectiveStartDate(LocalDate.now()).plannedEndDate(LocalDate.now().plusDays(30))
                .status(BoardingAllocationStatus.PENDING_APPROVAL)
                .guardianAuthRequired(true).guardianAuthorisedAt(null).build();
        when(allocRepo.findByIdForUpdate(allocId, orgId, branchId)).thenReturn(Optional.of(pending));
        when(bedRepo.findByIdForUpdate(bedAId, orgId, branchId))
                .thenReturn(Optional.of(HostelBed.builder().id(bedAId).roomId(roomId).status(BedStatus.AVAILABLE).build()));

        assertThatThrownBy(() -> service.approve(orgId, branchId, allocId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Guardian authorisation is required");

        pending.setGuardianAuthorisedAt(java.time.Instant.now());
        when(allocRepo.existsOverlappingBedAllocation(eq(orgId), eq(bedAId), any(), eq(allocId), any(), any(), any()))
                .thenReturn(true);
        assertThatThrownBy(() -> service.approve(orgId, branchId, allocId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("bed already has an overlapping");

        when(allocRepo.existsOverlappingBedAllocation(eq(orgId), eq(bedAId), any(), eq(allocId), any(), any(), any()))
                .thenReturn(false);
        when(allocRepo.existsOverlappingStudentAllocation(eq(orgId), eq(studentId), any(), eq(allocId), any(), any(), any()))
                .thenReturn(true);
        assertThatThrownBy(() -> service.approve(orgId, branchId, allocId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("student already has an overlapping");
    }

    @Test
    void atomicTransferUpdatesBothAllocationsFreesOldBedOccupiesNewBedAndPreservesHistory() {
        UUID oldAllocId = UUID.randomUUID();
        LocalDate start = LocalDate.now().minusDays(10);
        LocalDate transferDate = LocalDate.now();
        LocalDate plannedEnd = LocalDate.now().plusDays(60);

        BoardingAllocation oldAlloc = BoardingAllocation.builder()
                .id(oldAllocId).organizationId(orgId).branchId(branchId)
                .studentProfileId(studentId).boardingCategoryId(categoryId)
                .buildingId(buildingId).roomId(roomId).bedId(bedAId)
                .effectiveStartDate(start).plannedEndDate(plannedEnd)
                .status(BoardingAllocationStatus.ACTIVE).guardianAuthRequired(false).build();
        HostelBed bedA = HostelBed.builder().id(bedAId).roomId(roomId).bedCode("B1").status(BedStatus.OCCUPIED).build();
        HostelBed bedB = HostelBed.builder().id(bedBId).roomId(roomId).bedCode("B2").status(BedStatus.AVAILABLE).build();

        when(allocRepo.findByIdForUpdate(oldAllocId, orgId, branchId)).thenReturn(Optional.of(oldAlloc));
        when(bedRepo.findByIdForUpdate(bedAId, orgId, branchId)).thenReturn(Optional.of(bedA));
        when(bedRepo.findByIdForUpdate(bedBId, orgId, branchId)).thenReturn(Optional.of(bedB));
        when(allocRepo.existsOverlappingBedAllocation(eq(orgId), eq(bedBId), any(), eq(oldAllocId), any(), any(), any()))
                .thenReturn(false);
        when(allocRepo.existsOverlappingStudentAllocation(eq(orgId), eq(studentId), any(), eq(oldAllocId), any(), any(), any()))
                .thenReturn(false);

        TransferResponse response = service.transfer(orgId, branchId, oldAllocId,
                new TransferAllocationRequest(bedBId, transferDate, "Moved to lower bunk"), null);

        assertThat(response.fromAllocationId()).isEqualTo(oldAllocId);
        assertThat(response.toAllocationId()).isNotEqualTo(oldAllocId);
        assertThat(oldAlloc.getStatus()).isEqualTo(BoardingAllocationStatus.TRANSFERRED);
        assertThat(oldAlloc.getActualEndDate()).isEqualTo(transferDate);
        assertThat(bedA.getStatus()).isEqualTo(BedStatus.AVAILABLE);
        assertThat(bedB.getStatus()).isEqualTo(BedStatus.OCCUPIED);

        ArgumentCaptor<BoardingAllocationHistory> histCaptor = ArgumentCaptor.forClass(BoardingAllocationHistory.class);
        verify(historyRepo, times(2)).saveAndFlush(histCaptor.capture());
        List<BoardingAllocationHistoryAction> actions = histCaptor.getAllValues().stream()
                .map(BoardingAllocationHistory::getAction).toList();
        assertThat(actions).containsExactly(
                BoardingAllocationHistoryAction.TRANSFERRED_OUT,
                BoardingAllocationHistoryAction.TRANSFERRED_IN);
        verify(outboxService).enqueue(any());
        verify(auditService).recordForOrganization(eq(orgId), eq(branchId), eq(actorId),
                eq("BOARDING_ALLOCATION_TRANSFERRED"), eq("BOARDING_TRANSFER"), eq(response.id()), anyString());
    }

    @Test
    void disabledHostelModuleBlocksAllocationWritesAndIdempotencyReplaysSafely() {
        UUID existingAllocId = UUID.randomUUID();
        when(idempotencyService.claimOrReplay(eq(orgId), eq(branchId), eq("HOSTEL"), eq("ALLOCATION_CREATE"),
                eq("idem-1"), eq(actorId), anyString(), any()))
                .thenReturn(new DomainIdempotencyService.ClaimResult(true,
                        DomainIdempotencyOperation.builder().resourceId(existingAllocId).build()));
        when(allocRepo.findByIdAndOrganizationIdAndBranchId(existingAllocId, orgId, branchId))
                .thenReturn(Optional.of(BoardingAllocation.builder()
                        .id(existingAllocId).organizationId(orgId).branchId(branchId)
                        .studentProfileId(studentId).boardingCategoryId(categoryId)
                        .buildingId(buildingId).roomId(roomId).bedId(bedAId)
                        .status(BoardingAllocationStatus.DRAFT).build()));

        AllocationResponse replayed = service.createAllocation(orgId, branchId, new CreateAllocationRequest(
                studentId, categoryId, bedAId, null, null, LocalDate.now(), null, false, null), "idem-1");
        assertThat(replayed.id()).isEqualTo(existingAllocId);
        verify(allocRepo, never()).saveAndFlush(any());

        when(accessEvaluator.requireOperationalWrite(
                eq(orgId), eq(branchId), eq(ManagedModule.HOSTEL), eq("HOSTEL_ALLOCATION_CREATE"), isNull(), isNull(), eq(false)))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "MODULE_DISABLED"));
        assertThatThrownBy(() -> service.createAllocation(orgId, branchId, new CreateAllocationRequest(
                studentId, categoryId, bedAId, null, null, LocalDate.now(), null, false, null), null))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("MODULE_DISABLED");
    }
}
