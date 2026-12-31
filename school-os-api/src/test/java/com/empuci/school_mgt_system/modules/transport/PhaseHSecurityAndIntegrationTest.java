package com.empuci.school_mgt_system.modules.transport;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.hostel.controller.HostelReportController;
import com.empuci.school_mgt_system.modules.hostel.controller.ParentHostelController;
import com.empuci.school_mgt_system.modules.hostel.entity.HostelWelfareAccessLog;
import com.empuci.school_mgt_system.modules.hostel.repository.*;
import com.empuci.school_mgt_system.modules.hostel.service.HostelWelfareAndMaintenanceService;
import com.empuci.school_mgt_system.modules.hostel.service.ParentHostelService;
import com.empuci.school_mgt_system.modules.media.service.RestrictedAttachmentService;
import com.empuci.school_mgt_system.modules.transport.controller.ParentTransportController;
import com.empuci.school_mgt_system.modules.transport.controller.TransportReportController;
import com.empuci.school_mgt_system.modules.transport.controller.TransportRouteAndAllocationController;
import com.empuci.school_mgt_system.modules.transport.dto.TransportRouteAndAllocationDtos.*;
import com.empuci.school_mgt_system.modules.transport.entity.TransportRoute;
import com.empuci.school_mgt_system.modules.transport.entity.TransportStudentAllocation;
import com.empuci.school_mgt_system.modules.transport.repository.*;
import com.empuci.school_mgt_system.modules.transport.service.TransportAllocationService;
import com.empuci.school_mgt_system.modules.transport.service.TransportRouteService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Phase H regression & HTTP verification tests covering:
 * - Welfare attachment permission ordering regression fix (403 + DENIED log before download/case lookup)
 * - MockMvc HTTP endpoints for routes, allocations, parent linked-child boundaries, and reports
 * - Tenant/branch context enforcement and report data separation
 */
class PhaseHSecurityAndIntegrationTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void bindContext() {
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
    }

    @AfterEach
    void clearContext() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void welfareAttachmentDownloadDeniesAndLogsBeforeTouchingStorageOrCaseLookup() {
        OperationalAccessEvaluator accessEvaluator = mock(OperationalAccessEvaluator.class);
        AuthorizationService authService = mock(AuthorizationService.class);
        HostelWelfareCaseRepository caseRepo = mock(HostelWelfareCaseRepository.class);
        HostelWelfareAccessLogRepository accessLogRepo = mock(HostelWelfareAccessLogRepository.class);
        RestrictedAttachmentService attachService = mock(RestrictedAttachmentService.class);

        when(accessEvaluator.requireActiveUser(orgId))
                .thenReturn(new AuthenticatedUser(userId, orgId, "owner@school.test"));
        when(authService.hasPermission(userId, orgId, branchId, "HOSTEL_WELFARE_ATTACHMENT_VIEW"))
                .thenReturn(false);
        when(accessLogRepo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));

        HostelWelfareAndMaintenanceService svc = new HostelWelfareAndMaintenanceService(
                accessEvaluator, authService, caseRepo,
                mock(HostelWelfareCaseHistoryRepository.class), accessLogRepo,
                mock(HostelInspectionRepository.class), mock(HostelMaintenanceRequestRepository.class),
                mock(HostelBuildingRepository.class), mock(HostelRoomRepository.class),
                mock(HostelBedRepository.class), attachService,
                mock(com.empuci.school_mgt_system.modules.audit.service.AuditService.class));

        UUID caseId = UUID.randomUUID();
        UUID attachmentId = UUID.randomUUID();

        assertThatThrownBy(() -> svc.downloadWelfareAttachment(orgId, branchId, caseId, attachmentId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        ArgumentCaptor<HostelWelfareAccessLog> logCap = ArgumentCaptor.forClass(HostelWelfareAccessLog.class);
        verify(accessLogRepo).saveAndFlush(logCap.capture());
        assertThat(logCap.getValue().getAction()).isEqualTo(HostelWelfareAccessLog.Action.DENIED);
        assertThat(logCap.getValue().getOutcome()).isEqualTo(HostelWelfareAccessLog.Outcome.DENIED);
        verifyNoInteractions(caseRepo, attachService);
    }

    @Test
    void routeAndParentHttpEndpointsEnforceStatusesAndLinkedChildDenial() throws Exception {
        TransportRouteService routeSvc = mock(TransportRouteService.class);
        TransportAllocationService allocSvc = mock(TransportAllocationService.class);
        ParentHostelService parentHostelSvc = mock(ParentHostelService.class);

        UUID routeId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        when(routeSvc.listRoutes(orgId, branchId)).thenReturn(List.of(new RouteResponse(
                routeId, branchId, null, "R1", "North Loop", null,
                TransportRoute.DirectionMode.ROUND_TRIP, 30, TransportRoute.Status.ACTIVE,
                UUID.randomUUID(), Instant.now())));
        when(allocSvc.listParentChildAllocations(orgId, childId))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Not linked"));
        when(parentHostelSvc.getChildHostelSummary(orgId, childId))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Not linked"));

        MockMvc mvc = MockMvcBuilders.standaloneSetup(
                new TransportRouteAndAllocationController(routeSvc, allocSvc),
                new ParentTransportController(allocSvc),
                new ParentHostelController(parentHostelSvc)
        ).build();

        mvc.perform(get("/transport/routes").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("R1"))
                .andExpect(jsonPath("$[0].seatCapacity").value(30));

        mvc.perform(get("/parents/me/transport/children/{id}/allocations", childId))
                .andExpect(status().isForbidden());

        mvc.perform(get("/parents/me/hostel/children/{id}/summary", childId))
                .andExpect(status().isForbidden());

        // Missing tenant context fails cleanly with 400
        TenantContext.clear();
        mvc.perform(get("/transport/routes"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void operationalReportsStayDomainSeparatedAndExcludeSensitiveData() throws Exception {
        OperationalAccessEvaluator accessEvaluator = mock(OperationalAccessEvaluator.class);
        when(accessEvaluator.requireHistoricalRead(orgId, branchId, "HOSTEL_REPORT_VIEW"))
                .thenReturn(new AuthenticatedUser(userId, orgId, "r@school.test"));
        when(accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_REPORT_VIEW"))
                .thenReturn(new AuthenticatedUser(userId, orgId, "r@school.test"));

        HostelBuildingRepository buildingRepo = mock(HostelBuildingRepository.class);
        HostelRoomRepository roomRepo = mock(HostelRoomRepository.class);
        HostelBedRepository bedRepo = mock(HostelBedRepository.class);
        BoardingAllocationRepository bAllocRepo = mock(BoardingAllocationRepository.class);
        HostelRollCallSessionRepository rcRepo = mock(HostelRollCallSessionRepository.class);
        HostelMealAttendanceEventRepository mealRepo = mock(HostelMealAttendanceEventRepository.class);

        when(buildingRepo.findByOrganizationIdAndBranchIdOrderByNameAsc(orgId, branchId)).thenReturn(List.of());
        when(roomRepo.findByOrganizationIdAndBranchIdOrderByRoomNumberAsc(orgId, branchId)).thenReturn(List.of());
        when(bedRepo.findByOrganizationIdAndBranchId(orgId, branchId)).thenReturn(List.of());
        when(bAllocRepo.findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId)).thenReturn(List.of());
        when(rcRepo.findByOrganizationIdAndBranchIdAndSessionDateOrderByCreatedAtDesc(eq(orgId), eq(branchId), any(LocalDate.class))).thenReturn(List.of());
        when(mealRepo.findByOrganizationIdAndBranchIdAndServiceDateOrderByRecordedAtDesc(eq(orgId), eq(branchId), any(LocalDate.class))).thenReturn(List.of());

        TransportProviderRepository provRepo = mock(TransportProviderRepository.class);
        TransportVehicleRepository vehRepo = mock(TransportVehicleRepository.class);
        TransportStaffProfileRepository staffRepo = mock(TransportStaffProfileRepository.class);
        TransportStaffAssignmentRepository assignRepo = mock(TransportStaffAssignmentRepository.class);
        TransportRouteRepository routeRepo = mock(TransportRouteRepository.class);
        TransportStudentAllocationRepository tAllocRepo = mock(TransportStudentAllocationRepository.class);
        TransportGpsDeviceRepository gpsRepo = mock(TransportGpsDeviceRepository.class);

        when(provRepo.findByOrganizationIdOrderByNameAsc(orgId)).thenReturn(List.of());
        when(vehRepo.findByOrganizationIdAndHomeBranchIdOrderByRegistrationNumberAsc(orgId, branchId)).thenReturn(List.of());
        when(staffRepo.findByOrganizationIdAndHomeBranchIdOrderByCreatedAtDesc(orgId, branchId)).thenReturn(List.of());
        when(assignRepo.findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(orgId, branchId)).thenReturn(List.of());
        when(routeRepo.findByOrganizationIdAndBranchIdOrderByNameAsc(orgId, branchId)).thenReturn(List.of());
        when(tAllocRepo.findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId)).thenReturn(List.of());
        when(gpsRepo.findByOrganizationIdOrderByLabelAsc(orgId)).thenReturn(List.of());

        MockMvc mvc = MockMvcBuilders.standaloneSetup(
                new HostelReportController(accessEvaluator, buildingRepo, roomRepo, bedRepo, bAllocRepo, rcRepo, mealRepo),
                new TransportReportController(accessEvaluator, provRepo, vehRepo, staffRepo, assignRepo, routeRepo, tAllocRepo, gpsRepo)
        ).build();

        String hostelJson = mvc.perform(get("/hostel/reports/operational-summary"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(hostelJson).doesNotContain("welfare").doesNotContain("dietary").doesNotContain("allergy");

        String transportJson = mvc.perform(get("/transport/reports/operational-summary"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(transportJson).doesNotContain("credential").doesNotContain("latitude").doesNotContain("longitude");
    }
}
