package com.empuci.school_mgt_system.modules.hostel;

import com.empuci.school_mgt_system.common.idempotency.DomainIdempotencyOperation;
import com.empuci.school_mgt_system.common.idempotency.DomainIdempotencyService;
import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutboxService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.hostel.dto.HostelOperationsDtos.*;
import com.empuci.school_mgt_system.modules.hostel.entity.*;
import com.empuci.school_mgt_system.modules.hostel.enums.BedStatus;
import com.empuci.school_mgt_system.modules.hostel.enums.BoardingAllocationStatus;
import com.empuci.school_mgt_system.modules.hostel.repository.*;
import com.empuci.school_mgt_system.modules.hostel.service.HostelMealService;
import com.empuci.school_mgt_system.modules.hostel.service.HostelRollCallAndLeaveService;
import com.empuci.school_mgt_system.modules.hostel.service.HostelWelfareAndMaintenanceService;
import com.empuci.school_mgt_system.modules.media.enums.RestrictedAttachmentDomain;
import com.empuci.school_mgt_system.modules.media.service.RestrictedAttachmentService;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class HostelOperationsServiceTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final UUID buildingId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final AuthenticatedUser actor = new AuthenticatedUser(actorId, orgId, "warden@school.test");

    private OperationalAccessEvaluator accessEvaluator;
    private AuthorizationService authService;
    private AuditService auditService;

    @BeforeEach
    void setUp() {
        accessEvaluator = mock(OperationalAccessEvaluator.class);
        authService = mock(AuthorizationService.class);
        auditService = mock(AuditService.class);
        when(accessEvaluator.requireActiveUser(orgId)).thenReturn(actor);
        when(accessEvaluator.requireHistoricalRead(eq(orgId), eq(branchId), anyString())).thenReturn(actor);
        when(accessEvaluator.requireOperationalWrite(
                eq(orgId), eq(branchId), eq(ManagedModule.HOSTEL), anyString(), any(), any(), eq(false)))
                .thenReturn(actor);
    }

    @Test
    void rollCallInitialisesApprovedLeaveSeparatelyAndPreservesCorrectionHistory() {
        HostelBuildingRepository buildings = mock(HostelBuildingRepository.class);
        BoardingAllocationRepository allocations = mock(BoardingAllocationRepository.class);
        HostelRollCallSessionRepository sessions = mock(HostelRollCallSessionRepository.class);
        HostelRollCallEntryRepository entries = mock(HostelRollCallEntryRepository.class);
        HostelRollCallEntryHistoryRepository entryHist = mock(HostelRollCallEntryHistoryRepository.class);
        HostelLeaveRequestRepository leaves = mock(HostelLeaveRequestRepository.class);
        HostelLeaveHistoryRepository leaveHist = mock(HostelLeaveHistoryRepository.class);
        DomainEventOutboxService outbox = mock(DomainEventOutboxService.class);

        UUID allocId = UUID.randomUUID();
        LocalDate date = LocalDate.of(2026, 12, 30);
        when(buildings.findByIdAndOrganizationIdAndBranchId(buildingId, orgId, branchId))
                .thenReturn(Optional.of(HostelBuilding.builder().id(buildingId).build()));
        when(sessions.saveAndFlush(any())).thenAnswer(i -> {
            HostelRollCallSession s = i.getArgument(0);
            if (s.getId() == null) s.setId(UUID.randomUUID());
            return s;
        });
        when(allocations.findByOrganizationIdAndBranchIdAndStatusOrderByCreatedAtDesc(
                orgId, branchId, BoardingAllocationStatus.ACTIVE))
                .thenReturn(List.of(BoardingAllocation.builder()
                        .id(allocId).organizationId(orgId).branchId(branchId)
                        .buildingId(buildingId).studentProfileId(studentId).build()));
        when(leaves.hasApprovedLeaveOverlapping(eq(orgId), eq(branchId), eq(studentId), any(), any()))
                .thenReturn(true);
        when(entries.saveAndFlush(any())).thenAnswer(i -> {
            HostelRollCallEntry e = i.getArgument(0);
            if (e.getId() == null) e.setId(UUID.randomUUID());
            return e;
        });

        var svc = new HostelRollCallAndLeaveService(
                accessEvaluator, buildings, allocations, sessions, entries, entryHist, leaves, leaveHist, auditService, outbox);

        RollCallSessionResponse opened = svc.openSession(orgId, branchId, new OpenRollCallRequest(
                buildingId, HostelRollCallSession.SessionType.EVENING, date, LocalTime.of(19, 0), LocalTime.of(20, 0), null));
        assertThat(opened.status()).isEqualTo(HostelRollCallSession.Status.OPEN);
        verify(entries).saveAndFlush(argThat(e -> e.getStatus() == HostelRollCallEntry.EntryStatus.APPROVED_LEAVE));
        verify(entryHist).saveAndFlush(argThat(h -> h.getAction() == HostelRollCallEntryHistory.Action.INITIALISED));

        // Leave approval MUST NOT record departure (D8 deferred flag = true).
        UUID leaveId = UUID.randomUUID();
        HostelLeaveRequest pending = HostelLeaveRequest.builder()
                .id(leaveId).organizationId(orgId).branchId(branchId).studentProfileId(studentId)
                .allocationId(allocId).leaveType(HostelLeaveRequest.LeaveType.WEEKEND).reason("Family")
                .expectedDepartureAt(Instant.now()).expectedReturnAt(Instant.now().plusSeconds(86400))
                .status(HostelLeaveRequest.Status.PENDING_APPROVAL)
                .guardianAuthRequired(true).guardianAuthorisedAt(Instant.now())
                .requestedBy(actorId).build();
        when(leaves.findByIdAndOrganizationIdAndBranchId(leaveId, orgId, branchId)).thenReturn(Optional.of(pending));
        when(leaves.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        LeaveResponse approved = svc.approveLeave(orgId, branchId, leaveId, new LeaveDecisionRequest("Approved"));
        assertThat(approved.status()).isEqualTo(HostelLeaveRequest.Status.APPROVED);
        assertThat(approved.gateDepartureDeferredPendingD8()).isTrue();
    }

    @Test
    void mealAttendanceRequiresEntitlementAndReplaysIdempotently() {
        HostelMealTypeRepository types = mock(HostelMealTypeRepository.class);
        HostelMealScheduleRepository schedules = mock(HostelMealScheduleRepository.class);
        HostelMealPlanRepository plans = mock(HostelMealPlanRepository.class);
        HostelMealPlanItemRepository planItems = mock(HostelMealPlanItemRepository.class);
        HostelStudentMealEntitlementRepository entitlements = mock(HostelStudentMealEntitlementRepository.class);
        HostelMealAttendanceEventRepository attendance = mock(HostelMealAttendanceEventRepository.class);
        HostelDietaryRequirementRepository dietary = mock(HostelDietaryRequirementRepository.class);
        HostelDietaryAccessLogRepository dietaryLogs = mock(HostelDietaryAccessLogRepository.class);
        StudentProfileRepository students = mock(StudentProfileRepository.class);
        DomainIdempotencyService idempotency = mock(DomainIdempotencyService.class);

        UUID schedId = UUID.randomUUID();
        UUID mealTypeId = UUID.randomUUID();
        LocalDate today = LocalDate.now();
        when(schedules.findByIdAndOrganizationIdAndBranchId(schedId, orgId, branchId))
                .thenReturn(Optional.of(HostelMealSchedule.builder().id(schedId).mealTypeId(mealTypeId).build()));
        when(students.findByIdAndBranchIdAndOrganizationId(studentId, branchId, orgId))
                .thenReturn(Optional.of(StudentProfile.builder().id(studentId).build()));
        when(attendance.findByOrganizationIdAndBranchIdAndStudentProfileIdAndMealScheduleIdAndServiceDate(
                orgId, branchId, studentId, schedId, today)).thenReturn(Optional.empty());
        when(entitlements.isStudentEntitledOnDate(orgId, branchId, studentId, mealTypeId, today)).thenReturn(false);

        var svc = new HostelMealService(
                accessEvaluator, authService, types, schedules, plans, planItems,
                entitlements, attendance, dietary, dietaryLogs, students, idempotency, auditService);

        // Consuming without entitlement is blocked
        assertThatThrownBy(() -> svc.recordMealAttendance(orgId, branchId,
                new RecordMealAttendanceRequest(studentId, schedId, today, HostelMealAttendanceEvent.Status.CONSUMED, null), null))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("entitlement");

        // Idempotent replay returns stored event without duplicate insert
        UUID evId = UUID.randomUUID();
        when(idempotency.claimOrReplay(eq(orgId), eq(branchId), eq("HOSTEL"), eq("MEAL_ATTENDANCE"),
                eq("meal-op-1"), eq(actorId), anyString(), any()))
                .thenReturn(new DomainIdempotencyService.ClaimResult(true,
                        DomainIdempotencyOperation.builder().resourceId(evId).build()));
        when(attendance.findById(evId)).thenReturn(Optional.of(HostelMealAttendanceEvent.builder()
                .id(evId).studentProfileId(studentId).mealScheduleId(schedId).mealTypeId(mealTypeId)
                .serviceDate(today).status(HostelMealAttendanceEvent.Status.CONSUMED).entitlementVerified(true).build()));
        assertThat(svc.recordMealAttendance(orgId, branchId,
                new RecordMealAttendanceRequest(studentId, schedId, today, HostelMealAttendanceEvent.Status.CONSUMED, null),
                "meal-op-1").id()).isEqualTo(evId);

        // Restricted dietary read denied & access-logged without explicit HOSTEL_DIETARY_VIEW
        when(authService.hasPermission(actorId, orgId, branchId, "HOSTEL_DIETARY_VIEW")).thenReturn(false);
        assertThatThrownBy(() -> svc.listDietary(orgId, branchId, studentId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("HOSTEL_DIETARY_VIEW");
        verify(dietaryLogs).saveAndFlush(argThat(l ->
                l.getAction() == HostelDietaryAccessLog.Action.DENIED
                        && l.getOutcome() == HostelDietaryAccessLog.Outcome.DENIED));
    }

    @Test
    void welfareAccessIsolatedAndMaintenanceBlocksAndClearsBedCapacity() {
        HostelWelfareCaseRepository cases = mock(HostelWelfareCaseRepository.class);
        HostelWelfareCaseHistoryRepository caseHist = mock(HostelWelfareCaseHistoryRepository.class);
        HostelWelfareAccessLogRepository welfareLogs = mock(HostelWelfareAccessLogRepository.class);
        HostelInspectionRepository inspections = mock(HostelInspectionRepository.class);
        HostelMaintenanceRequestRepository maintRepo = mock(HostelMaintenanceRequestRepository.class);
        HostelBuildingRepository buildings = mock(HostelBuildingRepository.class);
        HostelRoomRepository rooms = mock(HostelRoomRepository.class);
        HostelBedRepository beds = mock(HostelBedRepository.class);
        RestrictedAttachmentService restricted = mock(RestrictedAttachmentService.class);

        var svc = new HostelWelfareAndMaintenanceService(
                accessEvaluator, authService, cases, caseHist, welfareLogs, inspections,
                maintRepo, buildings, rooms, beds, restricted, auditService);

        when(authService.hasPermission(actorId, orgId, branchId, "HOSTEL_WELFARE_VIEW")).thenReturn(false);
        assertThatThrownBy(() -> svc.listWelfareCases(orgId, branchId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("HOSTEL_WELFARE_VIEW");
        verify(welfareLogs).saveAndFlush(argThat(l ->
                l.getAction() == HostelWelfareAccessLog.Action.DENIED
                        && l.getOutcome() == HostelWelfareAccessLog.Outcome.DENIED));

        // Maintenance request with blocksCapacity=true sets bed to MAINTENANCE, and clears only once COMPLETED.
        UUID bedId = UUID.randomUUID();
        HostelBed bed = HostelBed.builder().id(bedId).status(BedStatus.AVAILABLE).build();
        when(buildings.findByIdAndOrganizationIdAndBranchId(buildingId, orgId, branchId))
                .thenReturn(Optional.of(HostelBuilding.builder().id(buildingId).build()));
        when(beds.findByIdForUpdate(bedId, orgId, branchId)).thenReturn(Optional.of(bed));
        when(maintRepo.saveAndFlush(any())).thenAnswer(i -> {
            HostelMaintenanceRequest m = i.getArgument(0);
            if (m.getId() == null) m.setId(UUID.randomUUID());
            return m;
        });

        MaintenanceResponse created = svc.createMaintenance(orgId, branchId, new CreateMaintenanceRequest(
                buildingId, null, bedId, "Broken bed rail", "Top rail loose",
                HostelMaintenanceRequest.Priority.HIGH, true, null));
        assertThat(bed.getStatus()).isEqualTo(BedStatus.MAINTENANCE);
        assertThat(created.blocksCapacity()).isTrue();

        HostelMaintenanceRequest stored = HostelMaintenanceRequest.builder()
                .id(created.id()).organizationId(orgId).branchId(branchId).buildingId(buildingId)
                .bedId(bedId).blocksCapacity(true).status(HostelMaintenanceRequest.Status.IN_PROGRESS)
                .clearedForUse(false).build();
        when(maintRepo.findByIdAndOrganizationIdAndBranchId(created.id(), orgId, branchId))
                .thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> svc.updateMaintenance(orgId, branchId, created.id(),
                new UpdateMaintenanceRequest(HostelMaintenanceRequest.Status.IN_PROGRESS, null, null, null, true)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("COMPLETED");

        MaintenanceResponse cleared = svc.updateMaintenance(orgId, branchId, created.id(),
                new UpdateMaintenanceRequest(HostelMaintenanceRequest.Status.COMPLETED, null, null, "Welded rail", true));
        assertThat(cleared.clearedForUse()).isTrue();
        assertThat(bed.getStatus()).isEqualTo(BedStatus.AVAILABLE);

        // Attachment delegation uses HOSTEL_WELFARE domain (never general assets).
        UUID caseId = UUID.randomUUID();
        UUID attId = UUID.randomUUID();
        when(authService.hasPermission(actorId, orgId, branchId, "HOSTEL_WELFARE_ATTACHMENT_VIEW")).thenReturn(true);
        when(cases.findByIdAndOrganizationIdAndBranchId(caseId, orgId, branchId))
                .thenReturn(Optional.of(HostelWelfareCase.builder().id(caseId).build()));
        svc.downloadWelfareAttachment(orgId, branchId, caseId, attId);
        verify(restricted).download(attId, RestrictedAttachmentDomain.HOSTEL_WELFARE, branchId);
    }
}
