package com.empuci.school_mgt_system.modules.transport;

import com.empuci.school_mgt_system.common.idempotency.DomainIdempotencyOperation;
import com.empuci.school_mgt_system.common.idempotency.DomainIdempotencyService;
import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.modulesettings.ModuleActivationService;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutboxService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.transport.dto.TransportRouteAndAllocationDtos.*;
import com.empuci.school_mgt_system.modules.transport.entity.*;
import com.empuci.school_mgt_system.modules.transport.repository.*;
import com.empuci.school_mgt_system.modules.transport.service.TransportAllocationService;
import com.empuci.school_mgt_system.modules.transport.service.TransportRouteService;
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

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TransportRouteAndAllocationServiceTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final AuthenticatedUser actor = new AuthenticatedUser(actorId, orgId, "ops@school.test");

    @Mock OperationalAccessEvaluator accessEvaluator;
    @Mock ModuleActivationService moduleActivationService;
    @Mock DomainIdempotencyService idempotencyService;
    @Mock StudentProfileRepository studentRepository;
    @Mock ParentStudentMappingRepository parentMappingRepository;
    @Mock TransportProviderRepository providerRepository;
    @Mock TransportServiceCalendarRepository calendarRepository;
    @Mock TransportRouteRepository routeRepository;
    @Mock TransportRouteRevisionRepository revisionRepository;
    @Mock TransportRouteStopRepository stopRepository;
    @Mock TransportRouteScheduleRepository scheduleRepository;
    @Mock TransportRouteHistoryRepository routeHistoryRepository;
    @Mock TransportStudentAllocationRepository allocationRepository;
    @Mock TransportAllocationHistoryRepository allocationHistoryRepository;
    @Mock DomainEventOutboxService outboxService;
    @Mock AuditService auditService;

    @InjectMocks TransportRouteService routeService;
    @InjectMocks TransportAllocationService allocationService;

    @BeforeEach
    void setUp() {
        when(accessEvaluator.requireActiveUser(orgId)).thenReturn(actor);
        when(accessEvaluator.requireOperationalWrite(eq(orgId), eq(branchId), eq(ManagedModule.TRANSPORTATION),
                anyString(), any(), any(), eq(false))).thenReturn(actor);
        when(routeHistoryRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(allocationHistoryRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void lockedRevisionRejectsStopAdditionAndScheduleRejectsDirectionMismatch() {
        UUID routeId = UUID.randomUUID();
        UUID revId = UUID.randomUUID();
        when(revisionRepository.findByIdAndOrganizationIdAndBranchId(revId, orgId, branchId))
                .thenReturn(Optional.of(TransportRouteRevision.builder()
                        .id(revId).organizationId(orgId).branchId(branchId).routeId(routeId)
                        .revisionNumber(1).isLockedByTrip(true).tripReferenceCount(1)
                        .status(TransportRouteRevision.Status.PUBLISHED).build()));

        assertThatThrownBy(() -> routeService.addStop(orgId, branchId, revId,
                new AddRouteStopRequest(1, "S1", "Main Gate", null, null, null, null,
                        true, true, LocalTime.of(7, 0), LocalTime.of(15, 0))))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        when(routeRepository.findByIdAndOrganizationIdAndBranchId(routeId, orgId, branchId))
                .thenReturn(Optional.of(TransportRoute.builder()
                        .id(routeId).organizationId(orgId).branchId(branchId)
                        .directionMode(TransportRoute.DirectionMode.AM_ONLY)
                        .seatCapacity(20).status(TransportRoute.Status.ACTIVE).build()));

        assertThatThrownBy(() -> routeService.createSchedule(orgId, branchId,
                new CreateRouteScheduleRequest(routeId, revId, UUID.randomUUID(),
                        TransportRouteSchedule.Direction.PM, LocalTime.of(14, 0), LocalTime.of(15, 0),
                        LocalDate.now(), null, null)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void roundTripSupportsDifferentStopsAndRoutesWhileTemporaryOverrideRequiresEndDateAndReason() {
        UUID studentId = UUID.randomUUID();
        UUID amRoute = UUID.randomUUID();
        UUID pmRoute = UUID.randomUUID();
        UUID amRev = UUID.randomUUID();
        UUID pmRev = UUID.randomUUID();
        UUID amPickup = UUID.randomUUID();
        UUID pmDropoff = UUID.randomUUID();

        when(studentRepository.findByIdAndBranchIdAndOrganizationId(studentId, branchId, orgId))
                .thenReturn(Optional.of(StudentProfile.builder().id(studentId).firstName("Ada").lastName("Obi").build()));
        when(studentRepository.findByIdAndOrganizationId(studentId, orgId))
                .thenReturn(Optional.of(StudentProfile.builder().id(studentId).firstName("Ada").lastName("Obi").build()));

        when(routeRepository.findByIdAndOrganizationIdAndBranchId(amRoute, orgId, branchId))
                .thenReturn(Optional.of(TransportRoute.builder().id(amRoute).organizationId(orgId).branchId(branchId)
                        .code("R-AM").name("North AM").directionMode(TransportRoute.DirectionMode.AM_ONLY)
                        .seatCapacity(20).currentRevisionId(amRev).status(TransportRoute.Status.ACTIVE).build()));
        when(routeRepository.findByIdAndOrganizationIdAndBranchId(pmRoute, orgId, branchId))
                .thenReturn(Optional.of(TransportRoute.builder().id(pmRoute).organizationId(orgId).branchId(branchId)
                        .code("R-PM").name("South PM").directionMode(TransportRoute.DirectionMode.PM_ONLY)
                        .seatCapacity(20).currentRevisionId(pmRev).status(TransportRoute.Status.ACTIVE).build()));
        when(revisionRepository.findByIdAndOrganizationIdAndBranchId(amRev, orgId, branchId))
                .thenReturn(Optional.of(TransportRouteRevision.builder().id(amRev).routeId(amRoute).seatCapacity(20).build()));
        when(revisionRepository.findByIdAndOrganizationIdAndBranchId(pmRev, orgId, branchId))
                .thenReturn(Optional.of(TransportRouteRevision.builder().id(pmRev).routeId(pmRoute).seatCapacity(20).build()));
        when(stopRepository.findByIdAndOrganizationIdAndBranchId(amPickup, orgId, branchId))
                .thenReturn(Optional.of(TransportRouteStop.builder().id(amPickup).routeRevisionId(amRev)
                        .stopName("North Plaza").pickupEligible(true).dropoffEligible(false).isActive(true).build()));
        when(stopRepository.findByIdAndOrganizationIdAndBranchId(pmDropoff, orgId, branchId))
                .thenReturn(Optional.of(TransportRouteStop.builder().id(pmDropoff).routeRevisionId(pmRev)
                        .stopName("South Estate").pickupEligible(false).dropoffEligible(true).isActive(true).build()));
        when(allocationRepository.saveAndFlush(any())).thenAnswer(i -> {
            TransportStudentAllocation a = i.getArgument(0);
            if (a.getId() == null) a.setId(UUID.randomUUID());
            return a;
        });

        // Temporary without end date/reason rejected
        assertThatThrownBy(() -> allocationService.createAllocationRequest(orgId, branchId,
                new CreateAllocationRequest(studentId, TransportStudentAllocation.ServicePattern.AM_ONLY,
                        LocalDate.now(), null, true, null, null,
                        List.of(new AllocationLegInput(TransportStudentAllocation.Direction.AM,
                                amRoute, amRev, amPickup, null, List.of((short) 1))))))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // Round-trip with different AM/PM routes and stops succeeds in PENDING_APPROVAL
        List<AllocationResponse> res = allocationService.createAllocationRequest(orgId, branchId,
                new CreateAllocationRequest(studentId, TransportStudentAllocation.ServicePattern.ROUND_TRIP,
                        LocalDate.now(), LocalDate.now().plusMonths(3), false, null, null,
                        List.of(
                                new AllocationLegInput(TransportStudentAllocation.Direction.AM,
                                        amRoute, amRev, amPickup, null, List.of((short) 1, (short) 2, (short) 3)),
                                new AllocationLegInput(TransportStudentAllocation.Direction.PM,
                                        pmRoute, pmRev, null, pmDropoff, List.of((short) 1, (short) 4, (short) 5))
                        )));
        assertThat(res).hasSize(2);
        assertThat(res.get(0).allocationGroupId()).isEqualTo(res.get(1).allocationGroupId());
        assertThat(res).allSatisfy(a -> assertThat(a.status()).isEqualTo(TransportStudentAllocation.Status.PENDING_APPROVAL));
    }

    @Test
    void approveAllocationUsesPessimisticLockAndRejectsWhenCapacityFull() {
        UUID allocId = UUID.randomUUID();
        UUID routeId = UUID.randomUUID();
        UUID revId = UUID.randomUUID();
        TransportStudentAllocation pending = TransportStudentAllocation.builder()
                .id(allocId).organizationId(orgId).branchId(branchId).studentProfileId(UUID.randomUUID())
                .routeId(routeId).routeRevisionId(revId)
                .direction(TransportStudentAllocation.Direction.AM)
                .servicePattern(TransportStudentAllocation.ServicePattern.AM_ONLY)
                .serviceDays(new Short[]{1, 2, 3})
                .effectiveFrom(LocalDate.now()).effectiveTo(LocalDate.now().plusMonths(1))
                .status(TransportStudentAllocation.Status.PENDING_APPROVAL).build();

        when(allocationRepository.findByIdAndOrganizationIdAndBranchId(allocId, orgId, branchId))
                .thenReturn(Optional.of(pending));
        when(routeRepository.findForUpdate(routeId, orgId, branchId))
                .thenReturn(Optional.of(TransportRoute.builder().id(routeId).seatCapacity(1)
                        .status(TransportRoute.Status.ACTIVE).build()));
        when(revisionRepository.findForUpdate(revId, orgId, branchId))
                .thenReturn(Optional.of(TransportRouteRevision.builder().id(revId).routeId(routeId).seatCapacity(1).build()));
        when(allocationRepository.findOverlappingOccupying(eq(orgId), eq(branchId), eq(routeId),
                eq(TransportStudentAllocation.Direction.AM), any(), any()))
                .thenReturn(List.of(TransportStudentAllocation.builder()
                        .id(UUID.randomUUID()).serviceDays(new Short[]{2})
                        .status(TransportStudentAllocation.Status.APPROVED).build()));

        assertThatThrownBy(() -> allocationService.approveAllocation(orgId, branchId, allocId, null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(routeRepository).findForUpdate(routeId, orgId, branchId);
        verify(revisionRepository).findForUpdate(revId, orgId, branchId);
    }

    @Test
    void parentCanOnlyAccessLinkedChildAndRequestAlwaysStaysPendingApproval() {
        UUID unlinkedChild = UUID.randomUUID();
        UUID linkedChild = UUID.randomUUID();
        when(parentMappingRepository.findByParentStudentAndOrganization(actorId, unlinkedChild, orgId))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> allocationService.listParentChildAllocations(orgId, unlinkedChild))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        UUID routeId = UUID.randomUUID();
        UUID revId = UUID.randomUUID();
        UUID stopId = UUID.randomUUID();
        Branch branch = Branch.builder().id(branchId).build();
        StudentProfile student = StudentProfile.builder().id(linkedChild).branch(branch).firstName("Tobi").lastName("A").build();

        when(parentMappingRepository.findByParentStudentAndOrganization(actorId, linkedChild, orgId))
                .thenReturn(Optional.of(ParentStudentMapping.builder().build()));
        when(studentRepository.findByIdAndOrganizationId(linkedChild, orgId)).thenReturn(Optional.of(student));
        when(studentRepository.findByIdAndBranchIdAndOrganizationId(linkedChild, branchId, orgId)).thenReturn(Optional.of(student));
        when(routeRepository.findByIdAndOrganizationIdAndBranchId(routeId, orgId, branchId))
                .thenReturn(Optional.of(TransportRoute.builder().id(routeId).organizationId(orgId).branchId(branchId)
                        .name("Route A").directionMode(TransportRoute.DirectionMode.ROUND_TRIP)
                        .seatCapacity(10).currentRevisionId(revId).status(TransportRoute.Status.ACTIVE).build()));
        when(revisionRepository.findByIdAndOrganizationIdAndBranchId(revId, orgId, branchId))
                .thenReturn(Optional.of(TransportRouteRevision.builder().id(revId).routeId(routeId).seatCapacity(10).build()));
        when(stopRepository.findByIdAndOrganizationIdAndBranchId(stopId, orgId, branchId))
                .thenReturn(Optional.of(TransportRouteStop.builder().id(stopId).routeRevisionId(revId)
                        .stopName("Gate 1").pickupEligible(true).dropoffEligible(true).isActive(true).build()));
        when(allocationRepository.saveAndFlush(any())).thenAnswer(i -> {
            TransportStudentAllocation a = i.getArgument(0);
            if (a.getId() == null) a.setId(UUID.randomUUID());
            when(allocationRepository.findByIdAndOrganizationIdAndBranchId(a.getId(), orgId, branchId))
                    .thenReturn(Optional.of(a));
            return a;
        });

        List<ParentAllocationView> out = allocationService.createParentAllocationRequest(orgId, linkedChild,
                new CreateAllocationRequest(linkedChild, TransportStudentAllocation.ServicePattern.AM_ONLY,
                        LocalDate.now(), null, false, null, null,
                        List.of(new AllocationLegInput(TransportStudentAllocation.Direction.AM,
                                routeId, revId, stopId, null, List.of((short) 1, (short) 2)))));

        assertThat(out).hasSize(1);
        assertThat(out.get(0).status()).isEqualTo(TransportStudentAllocation.Status.PENDING_APPROVAL);
        assertThat(out.get(0).requestedBySource()).isEqualTo(TransportStudentAllocation.RequestSource.PARENT_REQUEST);
    }

    @Test
    void duplicateIdempotencyKeyReplaysWithoutCreatingNewAllocation() {
        UUID studentId = UUID.randomUUID();
        UUID existingAllocId = UUID.randomUUID();
        when(studentRepository.findByIdAndBranchIdAndOrganizationId(studentId, branchId, orgId))
                .thenReturn(Optional.of(StudentProfile.builder().id(studentId).firstName("Z").lastName("K").build()));
        when(idempotencyService.claimOrReplay(eq(orgId), eq(branchId), eq("TRANSPORT"),
                eq("ALLOCATION_CREATE"), eq("idem-1"), eq(actorId), anyString(), isNull()))
                .thenReturn(new DomainIdempotencyService.ClaimResult(true,
                        DomainIdempotencyOperation.builder().id(UUID.randomUUID())
                                .status(DomainIdempotencyOperation.Status.COMPLETED).build()));
        when(allocationRepository.findByOrganizationIdAndStudentProfileIdOrderByEffectiveFromDesc(orgId, studentId))
                .thenReturn(List.of(TransportStudentAllocation.builder().id(existingAllocId)
                        .organizationId(orgId).branchId(branchId).studentProfileId(studentId)
                        .routeId(UUID.randomUUID()).routeRevisionId(UUID.randomUUID())
                        .direction(TransportStudentAllocation.Direction.AM)
                        .servicePattern(TransportStudentAllocation.ServicePattern.AM_ONLY)
                        .serviceDays(new Short[]{1}).effectiveFrom(LocalDate.now())
                        .status(TransportStudentAllocation.Status.PENDING_APPROVAL)
                        .idempotencyKey("idem-1").build()));

        List<AllocationResponse> replay = allocationService.createAllocationRequest(orgId, branchId,
                new CreateAllocationRequest(studentId, TransportStudentAllocation.ServicePattern.AM_ONLY,
                        LocalDate.now(), null, false, null, "idem-1",
                        List.of(new AllocationLegInput(TransportStudentAllocation.Direction.AM,
                                UUID.randomUUID(), null, UUID.randomUUID(), null, List.of((short) 1)))));

        assertThat(replay).hasSize(1);
        assertThat(replay.get(0).id()).isEqualTo(existingAllocId);
        verify(allocationRepository, never()).saveAndFlush(any());
    }
}
