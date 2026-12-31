package com.empuci.school_mgt_system.modules.hostel;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.modulesettings.ModuleActivationService;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutboxService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.hostel.entity.*;
import com.empuci.school_mgt_system.modules.hostel.enums.BoardingAllocationStatus;
import com.empuci.school_mgt_system.modules.hostel.repository.*;
import com.empuci.school_mgt_system.modules.hostel.service.ParentHostelService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ParentHostelServiceTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID parentId = UUID.randomUUID();
    private final AuthenticatedUser parent = new AuthenticatedUser(parentId, orgId, "parent@school.test");

    @Mock OperationalAccessEvaluator accessEvaluator;
    @Mock ModuleActivationService moduleActivationService;
    @Mock ParentStudentMappingRepository parentMappingRepository;
    @Mock StudentProfileRepository studentRepository;
    @Mock BoardingAllocationRepository allocationRepository;
    @Mock HostelBuildingRepository buildingRepository;
    @Mock HostelRoomRepository roomRepository;
    @Mock HostelBedRepository bedRepository;
    @Mock HostelLeaveRequestRepository leaveRepository;
    @Mock HostelLeaveHistoryRepository leaveHistoryRepository;
    @Mock DomainEventOutboxService outboxService;
    @Mock AuditService auditService;

    @InjectMocks ParentHostelService service;

    @BeforeEach
    void setUp() {
        when(accessEvaluator.requireActiveUser(orgId)).thenReturn(parent);
        when(leaveHistoryRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void unlinkedParentIsRejectedFromHostelSummary() {
        UUID childId = UUID.randomUUID();
        when(parentMappingRepository.findByParentStudentAndOrganization(parentId, childId, orgId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getChildHostelSummary(orgId, childId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void linkedParentSummaryExcludesSensitiveDataAndLeaveRequestStaysPendingReview() {
        UUID childId = UUID.randomUUID();
        UUID allocId = UUID.randomUUID();
        UUID buildingId = UUID.randomUUID();
        UUID roomId = UUID.randomUUID();
        UUID bedId = UUID.randomUUID();

        when(parentMappingRepository.findByParentStudentAndOrganization(parentId, childId, orgId))
                .thenReturn(Optional.of(ParentStudentMapping.builder().build()));
        when(studentRepository.findByIdAndOrganizationId(childId, orgId))
                .thenReturn(Optional.of(StudentProfile.builder().id(childId).branch(Branch.builder().id(branchId).build()).build()));
        when(allocationRepository.findByOrganizationIdAndStudentProfileIdOrderByEffectiveStartDateDesc(orgId, childId))
                .thenReturn(List.of(BoardingAllocation.builder()
                        .id(allocId).organizationId(orgId).branchId(branchId)
                        .studentProfileId(childId).buildingId(buildingId).roomId(roomId).bedId(bedId)
                        .status(BoardingAllocationStatus.ACTIVE).effectiveStartDate(LocalDate.now()).build()));
        when(buildingRepository.findByIdAndOrganizationIdAndBranchId(buildingId, orgId, branchId))
                .thenReturn(Optional.of(HostelBuilding.builder().id(buildingId).name("North Hall").build()));
        when(roomRepository.findByIdAndOrganizationIdAndBranchId(roomId, orgId, branchId))
                .thenReturn(Optional.of(HostelRoom.builder().id(roomId).roomNumber("101").build()));
        when(bedRepository.findByIdAndOrganizationIdAndBranchId(bedId, orgId, branchId))
                .thenReturn(Optional.of(HostelBed.builder().id(bedId).bedCode("B1").build()));
        when(leaveRepository.findByOrganizationIdAndStudentProfileIdOrderByExpectedDepartureAtDesc(orgId, childId))
                .thenReturn(List.of());

        var summary = service.getChildHostelSummary(orgId, childId);
        assertThat(summary.allocations()).hasSize(1);
        assertThat(summary.allocations().get(0).buildingName()).isEqualTo("North Hall");

        when(allocationRepository.findByIdAndOrganizationIdAndBranchId(allocId, orgId, branchId))
                .thenReturn(Optional.of(BoardingAllocation.builder()
                        .id(allocId).organizationId(orgId).branchId(branchId)
                        .studentProfileId(childId).status(BoardingAllocationStatus.ACTIVE).build()));
        when(leaveRepository.saveAndFlush(any())).thenAnswer(i -> {
            HostelLeaveRequest r = i.getArgument(0);
            if (r.getId() == null) r.setId(UUID.randomUUID());
            return r;
        });

        var req = service.submitLeaveRequest(orgId, childId, new ParentHostelService.CreateParentLeaveRequest(
                allocId, HostelLeaveRequest.LeaveType.WEEKEND, "Private family reason", "Home", "0800",
                Instant.now().plusSeconds(3600), Instant.now().plusSeconds(86400)));

        assertThat(req.status()).isEqualTo(HostelLeaveRequest.Status.PENDING_REVIEW);
        assertThat(req.gateDepartureDeferredPendingD8()).isTrue();
        verify(moduleActivationService).assertEnabledForWrite(orgId, branchId, ManagedModule.HOSTEL);
        verify(outboxService).enqueue(argThat(env ->
                "HOSTEL_LEAVE_PARENT_REQUESTED".equals(env.eventType())
                        && !env.payloadJson().contains("Private family reason")
                        && !env.payloadJson().contains("Home")));
    }
}
