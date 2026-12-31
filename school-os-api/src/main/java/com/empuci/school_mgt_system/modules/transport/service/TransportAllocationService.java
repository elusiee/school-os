package com.empuci.school_mgt_system.modules.transport.service;

import com.empuci.school_mgt_system.common.idempotency.DomainIdempotencyService;
import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.modulesettings.ModuleActivationService;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutbox;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutboxService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.transport.dto.TransportFoundationDtos.HistoryEntryResponse;
import com.empuci.school_mgt_system.modules.transport.dto.TransportRouteAndAllocationDtos.*;
import com.empuci.school_mgt_system.modules.transport.entity.*;
import com.empuci.school_mgt_system.modules.transport.repository.*;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Phase F (T2-E & T2-F) — Student transportation allocations (AM/PM independent,
 * one-way/round-trip, different pickup/drop-off stops, temporary overrides, approval workflow),
 * transactional pessimistic-lock capacity enforcement ({@code SELECT ... FOR UPDATE}),
 * durable idempotency, and linked-child parent request access (never direct approval).
 */
@Service
@RequiredArgsConstructor
public class TransportAllocationService {

    private static final LocalDate OPEN_END_SENTINEL = LocalDate.of(9999, 12, 31);

    private final OperationalAccessEvaluator accessEvaluator;
    private final ModuleActivationService moduleActivationService;
    private final DomainIdempotencyService idempotencyService;
    private final StudentProfileRepository studentRepository;
    private final ParentStudentMappingRepository parentMappingRepository;
    private final TransportRouteRepository routeRepository;
    private final TransportRouteRevisionRepository revisionRepository;
    private final TransportRouteStopRepository stopRepository;
    private final TransportStudentAllocationRepository allocationRepository;
    private final TransportAllocationHistoryRepository historyRepository;
    private final DomainEventOutboxService outboxService;
    private final AuditService auditService;

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<AllocationResponse> listAllocations(UUID orgId, UUID branchId, TransportStudentAllocation.Status status) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_ALLOCATION_VIEW");
        List<TransportStudentAllocation> rows = status != null
                ? allocationRepository.findByOrganizationIdAndBranchIdAndStatusOrderByCreatedAtDesc(orgId, branchId, status)
                : allocationRepository.findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId);
        return rows.stream().map(this::toAllocationResponse).toList();
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public RouteCapacitySnapshot routeCapacity(UUID orgId, UUID branchId, UUID routeId,
                                               TransportStudentAllocation.Direction direction,
                                               LocalDate from, LocalDate to) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_ALLOCATION_VIEW");
        TransportRoute route = routeRepository.findByIdAndOrganizationIdAndBranchId(routeId, orgId, branchId)
                .orElseThrow(() -> notFound("Route not found in this branch"));
        LocalDate start = from != null ? from : LocalDate.now();
        LocalDate end = to != null ? to : start;
        int peak = computePeakOccupancy(orgId, branchId, routeId, direction, start, end,
                List.of((short) 1, (short) 2, (short) 3, (short) 4, (short) 5, (short) 6, (short) 7), null);
        return new RouteCapacitySnapshot(routeId, direction, route.getSeatCapacity(),
                peak, Math.max(0, route.getSeatCapacity() - peak));
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public List<AllocationResponse> createAllocationRequest(UUID orgId, UUID branchId, CreateAllocationRequest req) {
        boolean isTemp = Boolean.TRUE.equals(req.isTemporary());
        String requiredPerm = isTemp ? "TRANSPORT_ALLOCATION_OVERRIDE" : "TRANSPORT_ALLOCATION_CREATE";
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, requiredPerm, null, null, false);
        return createAllocationInternal(orgId, branchId, actor.userId(),
                TransportStudentAllocation.RequestSource.STAFF, req);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AllocationResponse approveAllocation(UUID orgId, UUID branchId, UUID allocationId, AllocationDecisionRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ALLOCATION_APPROVE", null, null, false);

        DomainIdempotencyService.ClaimResult claim = null;
        if (req != null && req.idempotencyKey() != null && !req.idempotencyKey().isBlank()) {
            claim = idempotencyService.claimOrReplay(orgId, branchId, "TRANSPORT",
                    "ALLOCATION_APPROVE", req.idempotencyKey(), actor.userId(),
                    allocationId + "|" + (req.decisionNotes() == null ? "" : req.decisionNotes()), null);
            if (claim.replay()) {
                return toAllocationResponse(requireAllocation(orgId, branchId, allocationId));
            }
        }

        TransportStudentAllocation alloc = requireAllocation(orgId, branchId, allocationId);
        if (alloc.getStatus() != TransportStudentAllocation.Status.PENDING_APPROVAL) {
            throw conflict("Only PENDING_APPROVAL allocations can be approved");
        }

        // Transactional pessimistic lock on route row before checking overlapping seat capacity
        TransportRoute route = routeRepository.findForUpdate(alloc.getRouteId(), orgId, branchId)
                .orElseThrow(() -> notFound("Route not found in this branch"));
        if (route.getStatus() != TransportRoute.Status.ACTIVE) {
            throw conflict("Cannot approve allocation on a route that is not ACTIVE");
        }
        TransportRouteRevision rev = revisionRepository.findForUpdate(alloc.getRouteRevisionId(), orgId, branchId)
                .orElseThrow(() -> notFound("Route revision not found"));

        int effectiveCapacity = Math.min(route.getSeatCapacity(), rev.getSeatCapacity());
        List<Short> days = alloc.getServiceDays() != null ? Arrays.asList(alloc.getServiceDays()) : List.of();
        int peak = computePeakOccupancy(orgId, branchId, alloc.getRouteId(), alloc.getDirection(),
                alloc.getEffectiveFrom(), alloc.getEffectiveTo(), days, alloc.getId());
        if (peak >= effectiveCapacity) {
            throw conflict("Route capacity exceeded for " + alloc.getDirection()
                    + " (" + peak + "/" + effectiveCapacity + " seats allocated on overlapping days)");
        }

        String prev = alloc.getStatus().name();
        alloc.setStatus(TransportStudentAllocation.Status.APPROVED);
        alloc.setApprovedBy(actor.userId());
        alloc.setApprovedAt(Instant.now());
        alloc.setDecisionNotes(req != null ? trimOrNull(req.decisionNotes()) : null);
        try {
            TransportStudentAllocation saved = allocationRepository.saveAndFlush(alloc);
            recordHistory(orgId, branchId, saved.getId(), "APPROVED", prev, "APPROVED",
                    "Allocation approved (seat " + (peak + 1) + "/" + effectiveCapacity + ")", actor.userId());
            outboxService.enqueue(new DomainEventOutboxService.EventEnvelope(
                    orgId, branchId, "TRANSPORT", "TRANSPORT_ALLOCATION_APPROVED", 1,
                    "TRANSPORT_STUDENT_ALLOCATION", saved.getId(), actor.userId(),
                    DomainEventOutbox.ActorSource.USER,
                    "transport-alloc-approved:" + saved.getId(), null, Instant.now(),
                    "{\"routeId\":\"" + route.getId() + "\",\"direction\":\"" + saved.getDirection() + "\"}"
            ));
            auditService.recordForOrganization(orgId, branchId, actor.userId(),
                    "TRANSPORT_ALLOCATION_APPROVED", "TRANSPORT_STUDENT_ALLOCATION", saved.getId(),
                    "routeId=" + route.getId() + ",dir=" + saved.getDirection());
            if (claim != null) {
                idempotencyService.complete(claim.operation().getId(), 200,
                        "{\"allocationId\":\"" + saved.getId() + "\",\"status\":\"APPROVED\"}", saved.getId());
            }
            return toAllocationResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("Student already has an overlapping approved/active allocation for " + alloc.getDirection());
        }
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AllocationResponse rejectAllocation(UUID orgId, UUID branchId, UUID allocationId, AllocationDecisionRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ALLOCATION_APPROVE", null, null, false);
        TransportStudentAllocation alloc = requireAllocation(orgId, branchId, allocationId);
        if (alloc.getStatus() != TransportStudentAllocation.Status.PENDING_APPROVAL) {
            throw conflict("Only PENDING_APPROVAL allocations can be rejected");
        }
        String prev = alloc.getStatus().name();
        alloc.setStatus(TransportStudentAllocation.Status.REJECTED);
        alloc.setApprovedBy(actor.userId());
        alloc.setApprovedAt(Instant.now());
        alloc.setDecisionNotes(req != null ? trimOrNull(req.decisionNotes()) : null);
        TransportStudentAllocation saved = allocationRepository.saveAndFlush(alloc);
        recordHistory(orgId, branchId, saved.getId(), "REJECTED", prev, "REJECTED",
                req != null && req.decisionNotes() != null && !req.decisionNotes().isBlank()
                        ? req.decisionNotes().trim() : "Allocation rejected", actor.userId());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "TRANSPORT_ALLOCATION_REJECTED", "TRANSPORT_STUDENT_ALLOCATION", saved.getId(), "from=" + prev);
        return toAllocationResponse(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public AllocationResponse cancelAllocation(UUID orgId, UUID branchId, UUID allocationId, CancelAllocationRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ALLOCATION_APPROVE", null, null, false);
        TransportStudentAllocation alloc = requireAllocation(orgId, branchId, allocationId);
        if (alloc.getStatus() == TransportStudentAllocation.Status.CANCELLED
                || alloc.getStatus() == TransportStudentAllocation.Status.ENDED) {
            throw conflict("Allocation is already closed");
        }
        String prev = alloc.getStatus().name();
        if (req != null && req.endDate() != null) {
            assertValidDates(alloc.getEffectiveFrom(), req.endDate());
            alloc.setEffectiveTo(req.endDate());
            alloc.setStatus(TransportStudentAllocation.Status.ENDED);
        } else {
            alloc.setStatus(TransportStudentAllocation.Status.CANCELLED);
        }
        TransportStudentAllocation saved = allocationRepository.saveAndFlush(alloc);
        recordHistory(orgId, branchId, saved.getId(), saved.getStatus().name(), prev, saved.getStatus().name(),
                req != null && req.reason() != null && !req.reason().isBlank()
                        ? req.reason().trim() : "Allocation closed", actor.userId());
        outboxService.enqueue(new DomainEventOutboxService.EventEnvelope(
                orgId, branchId, "TRANSPORT", "TRANSPORT_ALLOCATION_" + saved.getStatus().name(), 1,
                "TRANSPORT_STUDENT_ALLOCATION", saved.getId(), actor.userId(),
                DomainEventOutbox.ActorSource.USER,
                "transport-alloc-" + saved.getStatus().name().toLowerCase() + ":" + saved.getId(), null, Instant.now(),
                "{\"status\":\"" + saved.getStatus() + "\"}"
        ));
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "TRANSPORT_ALLOCATION_" + saved.getStatus().name(), "TRANSPORT_STUDENT_ALLOCATION", saved.getId(),
                "from=" + prev);
        return toAllocationResponse(saved);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<HistoryEntryResponse> listAllocationHistory(UUID orgId, UUID branchId, UUID allocationId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_ALLOCATION_VIEW");
        requireAllocation(orgId, branchId, allocationId);
        return historyRepository.findByOrganizationIdAndBranchIdAndAllocationIdOrderByRecordedAtDesc(
                orgId, branchId, allocationId)
                .stream().map(h -> new HistoryEntryResponse(h.getId(), h.getEventType(), h.getFromStatus(),
                        h.getToStatus(), h.getSummary(), h.getActorUserId(), h.getRecordedAt())).toList();
    }

    // ---------------- Linked-Child Parent Access (read + request ONLY) ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<ParentAllocationView> listParentChildAllocations(UUID orgId, UUID studentId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        boolean linked = parentMappingRepository
                .findByParentStudentAndOrganization(actor.userId(), studentId, orgId).isPresent();
        if (!linked) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only view transport allocations for your linked children");
        }
        return allocationRepository.findByOrganizationIdAndStudentProfileIdOrderByEffectiveFromDesc(orgId, studentId)
                .stream().map(this::toParentView).toList();
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<ParentRouteOption> listParentChildRoutes(UUID orgId, UUID studentId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        boolean linked = parentMappingRepository
                .findByParentStudentAndOrganization(actor.userId(), studentId, orgId).isPresent();
        if (!linked) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only browse routes for your linked children");
        }
        StudentProfile student = studentRepository.findByIdAndOrganizationId(studentId, orgId)
                .orElseThrow(() -> notFound("Student not found"));
        UUID branchId = student.getBranch().getId();
        return routeRepository.findByOrganizationIdAndBranchIdOrderByNameAsc(orgId, branchId).stream()
                .filter(r -> r.getStatus() == TransportRoute.Status.ACTIVE && r.getCurrentRevisionId() != null)
                .map(r -> new ParentRouteOption(r.getId(), r.getCode(), r.getName(), r.getDirectionMode()))
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<ParentStopOption> listParentChildRouteStops(UUID orgId, UUID studentId, UUID routeId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        boolean linked = parentMappingRepository
                .findByParentStudentAndOrganization(actor.userId(), studentId, orgId).isPresent();
        if (!linked) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only browse stops for your linked children");
        }
        StudentProfile student = studentRepository.findByIdAndOrganizationId(studentId, orgId)
                .orElseThrow(() -> notFound("Student not found"));
        UUID branchId = student.getBranch().getId();
        TransportRoute route = routeRepository.findByIdAndOrganizationIdAndBranchId(routeId, orgId, branchId)
                .filter(r -> r.getStatus() == TransportRoute.Status.ACTIVE && r.getCurrentRevisionId() != null)
                .orElseThrow(() -> notFound("Active route not found for linked child's branch"));
        return stopRepository.findByOrganizationIdAndBranchIdAndRouteRevisionIdOrderByStopSequenceAsc(
                orgId, branchId, route.getCurrentRevisionId()).stream()
                .filter(s -> Boolean.TRUE.equals(s.getIsActive()))
                .map(s -> new ParentStopOption(s.getId(), s.getStopSequence(), s.getStopName(),
                        Boolean.TRUE.equals(s.getPickupEligible()), Boolean.TRUE.equals(s.getDropoffEligible())))
                .toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public List<ParentAllocationView> createParentAllocationRequest(UUID orgId, UUID studentId, CreateAllocationRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        boolean linked = parentMappingRepository
                .findByParentStudentAndOrganization(actor.userId(), studentId, orgId).isPresent();
        if (!linked) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only request transport changes for your linked children");
        }
        if (!studentId.equals(req.studentProfileId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student ID mismatch");
        }
        StudentProfile student = studentRepository.findByIdAndOrganizationId(studentId, orgId)
                .orElseThrow(() -> notFound("Student not found"));
        UUID branchId = student.getBranch().getId();
        moduleActivationService.assertEnabledForWrite(orgId, branchId, ManagedModule.TRANSPORTATION);
        // Parent requests NEVER directly approve or mutate existing allocations
        List<AllocationResponse> created = createAllocationInternal(orgId, branchId, actor.userId(),
                TransportStudentAllocation.RequestSource.PARENT_REQUEST, req);
        return created.stream()
                .map(a -> allocationRepository.findByIdAndOrganizationIdAndBranchId(a.id(), orgId, branchId).orElseThrow())
                .map(this::toParentView).toList();
    }

    // ---------------- Core Internal Creation Logic ----------------

    private List<AllocationResponse> createAllocationInternal(
            UUID orgId, UUID branchId, UUID actorUserId,
            TransportStudentAllocation.RequestSource source, CreateAllocationRequest req) {
        assertValidDates(req.effectiveFrom(), req.effectiveTo());
        boolean isTemp = Boolean.TRUE.equals(req.isTemporary());
        if (isTemp && (req.effectiveTo() == null || req.overrideReason() == null || req.overrideReason().isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Temporary overrides require both an end date and a reason");
        }
        studentRepository.findByIdAndBranchIdAndOrganizationId(req.studentProfileId(), branchId, orgId)
                .orElseThrow(() -> notFound("Student not found in this branch"));

        if (req.servicePattern() == TransportStudentAllocation.ServicePattern.ROUND_TRIP && req.legs().size() != 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "ROUND_TRIP allocations must supply both AM and PM legs");
        }
        Set<TransportStudentAllocation.Direction> seenDirs = new HashSet<>();
        for (AllocationLegInput leg : req.legs()) {
            if (!seenDirs.add(leg.direction())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Duplicate direction leg supplied: " + leg.direction());
            }
        }

        DomainIdempotencyService.ClaimResult claim = null;
        if (req.idempotencyKey() != null && !req.idempotencyKey().isBlank()) {
            claim = idempotencyService.claimOrReplay(orgId, branchId, "TRANSPORT",
                    "ALLOCATION_CREATE", req.idempotencyKey(), actorUserId,
                    req.studentProfileId() + "|" + req.servicePattern() + "|" + req.effectiveFrom() + "|" + req.legs().size(), null);
            if (claim.replay()) {
                return allocationRepository.findByOrganizationIdAndStudentProfileIdOrderByEffectiveFromDesc(
                        orgId, req.studentProfileId()).stream()
                        .filter(a -> req.idempotencyKey().equals(a.getIdempotencyKey()))
                        .map(this::toAllocationResponse).toList();
            }
        }

        UUID groupId = UUID.randomUUID();
        List<AllocationResponse> created = new ArrayList<>();
        for (AllocationLegInput leg : req.legs()) {
            TransportRoute route = routeRepository.findByIdAndOrganizationIdAndBranchId(leg.routeId(), orgId, branchId)
                    .orElseThrow(() -> notFound("Route not found in this branch"));
            if (route.getDirectionMode() == TransportRoute.DirectionMode.AM_ONLY
                    && leg.direction() == TransportStudentAllocation.Direction.PM) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "AM_ONLY route cannot serve a PM leg");
            }
            if (route.getDirectionMode() == TransportRoute.DirectionMode.PM_ONLY
                    && leg.direction() == TransportStudentAllocation.Direction.AM) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PM_ONLY route cannot serve an AM leg");
            }
            UUID revId = leg.routeRevisionId() != null ? leg.routeRevisionId() : route.getCurrentRevisionId();
            if (revId == null) {
                throw conflict("Route has no active revision configured");
            }
            TransportRouteRevision rev = revisionRepository.findByIdAndOrganizationIdAndBranchId(revId, orgId, branchId)
                    .orElseThrow(() -> notFound("Route revision not found"));
            if (!rev.getRouteId().equals(route.getId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Route revision does not match selected route");
            }

            if (leg.pickupStopId() == null && leg.dropoffStopId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one pickup or drop-off stop is required");
            }
            if (leg.pickupStopId() != null) {
                TransportRouteStop pickup = stopRepository.findByIdAndOrganizationIdAndBranchId(leg.pickupStopId(), orgId, branchId)
                        .orElseThrow(() -> notFound("Pickup stop not found in this branch"));
                if (!pickup.getRouteRevisionId().equals(revId) || !Boolean.TRUE.equals(pickup.getPickupEligible())
                        || !Boolean.TRUE.equals(pickup.getIsActive())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected pickup stop is not eligible on this route revision");
                }
            }
            if (leg.dropoffStopId() != null) {
                TransportRouteStop dropoff = stopRepository.findByIdAndOrganizationIdAndBranchId(leg.dropoffStopId(), orgId, branchId)
                        .orElseThrow(() -> notFound("Drop-off stop not found in this branch"));
                if (!dropoff.getRouteRevisionId().equals(revId) || !Boolean.TRUE.equals(dropoff.getDropoffEligible())
                        || !Boolean.TRUE.equals(dropoff.getIsActive())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected drop-off stop is not eligible on this route revision");
                }
            }

            Short[] days = TransportRouteService.normalizeDays(leg.serviceDays());
            TransportStudentAllocation saved = allocationRepository.saveAndFlush(TransportStudentAllocation.builder()
                    .organizationId(orgId).branchId(branchId).providerId(route.getProviderId())
                    .allocationGroupId(groupId).studentProfileId(req.studentProfileId())
                    .routeId(route.getId()).routeRevisionId(revId)
                    .direction(leg.direction()).servicePattern(req.servicePattern())
                    .pickupStopId(leg.pickupStopId()).dropoffStopId(leg.dropoffStopId())
                    .serviceDays(days).effectiveFrom(req.effectiveFrom()).effectiveTo(req.effectiveTo())
                    .isTemporary(isTemp).overrideReason(trimOrNull(req.overrideReason()))
                    .status(TransportStudentAllocation.Status.PENDING_APPROVAL)
                    .requestedBySource(source).requestedBy(actorUserId)
                    .idempotencyKey(trimOrNull(req.idempotencyKey())).build());

            recordHistory(orgId, branchId, saved.getId(), "REQUESTED", null, "PENDING_APPROVAL",
                    "Requested via " + source + (isTemp ? " (temporary override)" : ""), actorUserId);
            auditService.recordForOrganization(orgId, branchId, actorUserId,
                    "TRANSPORT_ALLOCATION_REQUESTED", "TRANSPORT_STUDENT_ALLOCATION", saved.getId(),
                    "routeId=" + route.getId() + ",dir=" + leg.direction() + ",source=" + source);
            created.add(toAllocationResponse(saved));
        }
        if (claim != null && !created.isEmpty()) {
            idempotencyService.complete(claim.operation().getId(), 201,
                    "{\"allocationGroupId\":\"" + groupId + "\",\"legs\":" + created.size() + "}",
                    created.get(0).id());
        }
        return created;
    }

    /**
     * Computes peak concurrent seat usage across overlapping occupying allocations
     * sharing at least one service day with {@code candidateDays}.
     */
    int computePeakOccupancy(UUID orgId, UUID branchId, UUID routeId,
                             TransportStudentAllocation.Direction direction,
                             LocalDate start, LocalDate end, List<Short> candidateDays, UUID excludeId) {
        LocalDate endBound = end != null ? end : OPEN_END_SENTINEL;
        List<TransportStudentAllocation> overlapping = allocationRepository
                .findOverlappingOccupying(orgId, branchId, routeId, direction, start, endBound);
        Set<Short> targetDays = new HashSet<>(candidateDays);
        int maxCount = 0;
        for (short day = 1; day <= 7; day++) {
            if (!targetDays.contains(day)) continue;
            final short isoDay = day;
            int countForDay = 0;
            for (TransportStudentAllocation a : overlapping) {
                if (excludeId != null && excludeId.equals(a.getId())) continue;
                if (a.getServiceDays() != null && Arrays.asList(a.getServiceDays()).contains(isoDay)) {
                    countForDay++;
                }
            }
            if (countForDay > maxCount) maxCount = countForDay;
        }
        return maxCount;
    }

    private TransportStudentAllocation requireAllocation(UUID orgId, UUID branchId, UUID id) {
        return allocationRepository.findByIdAndOrganizationIdAndBranchId(id, orgId, branchId)
                .orElseThrow(() -> notFound("Transport allocation not found in this branch"));
    }

    private void recordHistory(UUID orgId, UUID branchId, UUID allocId, String eventType,
                               String fromStatus, String toStatus, String summary, UUID actorId) {
        historyRepository.saveAndFlush(TransportAllocationHistory.builder()
                .organizationId(orgId).branchId(branchId).allocationId(allocId)
                .eventType(eventType).fromStatus(fromStatus).toStatus(toStatus)
                .summary(summary).actorUserId(actorId).build());
    }

    private AllocationResponse toAllocationResponse(TransportStudentAllocation a) {
        String studentName = studentRepository.findByIdAndOrganizationId(a.getStudentProfileId(), a.getOrganizationId())
                .map(s -> (s.getFirstName() + " " + s.getLastName()).trim()).orElse("Student");
        TransportRoute route = routeRepository.findByIdAndOrganizationIdAndBranchId(
                a.getRouteId(), a.getOrganizationId(), a.getBranchId()).orElse(null);
        String pickupName = a.getPickupStopId() != null
                ? stopRepository.findByIdAndOrganizationIdAndBranchId(a.getPickupStopId(), a.getOrganizationId(), a.getBranchId())
                        .map(TransportRouteStop::getStopName).orElse(null)
                : null;
        String dropoffName = a.getDropoffStopId() != null
                ? stopRepository.findByIdAndOrganizationIdAndBranchId(a.getDropoffStopId(), a.getOrganizationId(), a.getBranchId())
                        .map(TransportRouteStop::getStopName).orElse(null)
                : null;
        return new AllocationResponse(a.getId(), a.getAllocationGroupId(), a.getStudentProfileId(), studentName,
                a.getRouteId(), route != null ? route.getCode() : "", route != null ? route.getName() : "",
                a.getRouteRevisionId(), a.getDirection(), a.getServicePattern(),
                a.getPickupStopId(), pickupName, a.getDropoffStopId(), dropoffName,
                a.getServiceDays() != null ? Arrays.asList(a.getServiceDays()) : List.of(),
                a.getEffectiveFrom(), a.getEffectiveTo(), Boolean.TRUE.equals(a.getIsTemporary()),
                a.getOverrideReason(), a.getStatus(), a.getRequestedBySource(),
                a.getRequestedBy(), a.getApprovedBy(), a.getApprovedAt(), a.getDecisionNotes(), a.getCreatedAt());
    }

    private ParentAllocationView toParentView(TransportStudentAllocation a) {
        String routeName = routeRepository.findByIdAndOrganizationIdAndBranchId(
                a.getRouteId(), a.getOrganizationId(), a.getBranchId())
                .map(TransportRoute::getName).orElse("Route");
        String pickupName = a.getPickupStopId() != null
                ? stopRepository.findByIdAndOrganizationIdAndBranchId(a.getPickupStopId(), a.getOrganizationId(), a.getBranchId())
                        .map(TransportRouteStop::getStopName).orElse(null)
                : null;
        String dropoffName = a.getDropoffStopId() != null
                ? stopRepository.findByIdAndOrganizationIdAndBranchId(a.getDropoffStopId(), a.getOrganizationId(), a.getBranchId())
                        .map(TransportRouteStop::getStopName).orElse(null)
                : null;
        return new ParentAllocationView(a.getId(), a.getStudentProfileId(), routeName,
                a.getDirection(), a.getServicePattern(), pickupName, dropoffName,
                a.getServiceDays() != null ? Arrays.asList(a.getServiceDays()) : List.of(),
                a.getEffectiveFrom(), a.getEffectiveTo(), Boolean.TRUE.equals(a.getIsTemporary()),
                a.getStatus(), a.getRequestedBySource());
    }

    private static void assertValidDates(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Effective start date cannot be after end date");
        }
    }

    private static String trimOrNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static ResponseStatusException notFound(String msg) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, msg);
    }

    private static ResponseStatusException conflict(String msg) {
        return new ResponseStatusException(HttpStatus.CONFLICT, msg);
    }
}
