package com.empuci.school_mgt_system.modules.transport.service;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutbox;
import com.empuci.school_mgt_system.common.outbox.DomainEventOutboxService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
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
 * Phase F (T2-A..D) — Configurable service calendars, routes, immutable route revisions
 * (prepared for T3 trip-reference locking), ordered route stops, and effective-dated schedules.
 */
@Service
@RequiredArgsConstructor
public class TransportRouteService {

    private final OperationalAccessEvaluator accessEvaluator;
    private final TransportProviderRepository providerRepository;
    private final TransportServiceCalendarRepository calendarRepository;
    private final TransportRouteRepository routeRepository;
    private final TransportRouteRevisionRepository revisionRepository;
    private final TransportRouteStopRepository stopRepository;
    private final TransportRouteScheduleRepository scheduleRepository;
    private final TransportRouteHistoryRepository historyRepository;
    private final DomainEventOutboxService outboxService;
    private final AuditService auditService;

    // ---------------- Service Calendars ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<ServiceCalendarResponse> listCalendars(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_ROUTE_VIEW");
        return calendarRepository.findByOrganizationIdAndBranchIdOrderByNameAsc(orgId, branchId)
                .stream().map(this::toCalendarResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public ServiceCalendarResponse createCalendar(UUID orgId, UUID branchId, CreateServiceCalendarRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ROUTE_MANAGE", null, null, false);
        assertValidDates(req.effectiveFrom(), req.effectiveTo());
        Short[] days = normalizeDays(req.operatingDays());
        String code = req.code().trim().toUpperCase();
        if (calendarRepository.existsByOrganizationIdAndBranchIdAndCodeIgnoreCase(orgId, branchId, code)) {
            throw conflict("Service calendar code already exists in this branch: " + code);
        }
        TransportServiceCalendar saved = calendarRepository.saveAndFlush(TransportServiceCalendar.builder()
                .organizationId(orgId).branchId(branchId).code(code).name(req.name().trim())
                .operatingDays(days).effectiveFrom(req.effectiveFrom()).effectiveTo(req.effectiveTo())
                .excludedDates(req.excludedDates() != null ? req.excludedDates() : List.of())
                .status(TransportServiceCalendar.Status.ACTIVE)
                .notes(trimOrNull(req.notes())).createdBy(actor.userId()).updatedBy(actor.userId()).build());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "TRANSPORT_CALENDAR_CREATED", "TRANSPORT_SERVICE_CALENDAR", saved.getId(), "code=" + code);
        return toCalendarResponse(saved);
    }

    // ---------------- Routes & Revisions ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<RouteResponse> listRoutes(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_ROUTE_VIEW");
        return routeRepository.findByOrganizationIdAndBranchIdOrderByNameAsc(orgId, branchId)
                .stream().map(this::toRouteResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RouteResponse createRoute(UUID orgId, UUID branchId, CreateRouteRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ROUTE_MANAGE", null, null, false);
        assertValidDates(req.effectiveFrom(), req.effectiveTo());
        if (req.providerId() != null) {
            providerRepository.findByIdAndOrganizationId(req.providerId(), orgId)
                    .orElseThrow(() -> notFound("Transport provider not found"));
        }
        String code = req.code().trim().toUpperCase();
        if (routeRepository.existsByOrganizationIdAndBranchIdAndCodeIgnoreCase(orgId, branchId, code)) {
            throw conflict("Route code already exists in this branch: " + code);
        }
        TransportRoute route = routeRepository.saveAndFlush(TransportRoute.builder()
                .organizationId(orgId).branchId(branchId).providerId(req.providerId())
                .code(code).name(req.name().trim()).description(trimOrNull(req.description()))
                .directionMode(req.directionMode()).seatCapacity(req.seatCapacity())
                .status(TransportRoute.Status.DRAFT)
                .createdBy(actor.userId()).updatedBy(actor.userId()).build());

        TransportRouteRevision rev1 = revisionRepository.saveAndFlush(TransportRouteRevision.builder()
                .organizationId(orgId).branchId(branchId).routeId(route.getId())
                .revisionNumber(1).label("Initial revision")
                .seatCapacity(req.seatCapacity()).effectiveFrom(req.effectiveFrom()).effectiveTo(req.effectiveTo())
                .status(TransportRouteRevision.Status.DRAFT).createdBy(actor.userId()).build());

        route.setCurrentRevisionId(rev1.getId());
        route = routeRepository.saveAndFlush(route);
        recordHistory(orgId, branchId, route.getId(), rev1.getId(), "ROUTE_CREATED", null, "DRAFT",
                "Route created with revision 1", actor.userId());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "TRANSPORT_ROUTE_CREATED", "TRANSPORT_ROUTE", route.getId(), "code=" + code);
        return toRouteResponse(route);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RouteResponse updateRouteStatus(UUID orgId, UUID branchId, UUID routeId, UpdateRouteStatusRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ROUTE_MANAGE",
                ResourceType.TRANSPORT_ROUTE, routeId, false);
        TransportRoute route = requireRoute(orgId, branchId, routeId);
        if (req.status() == TransportRoute.Status.ACTIVE) {
            if (route.getCurrentRevisionId() == null) {
                throw conflict("Route must have a revision before activation");
            }
            List<TransportRouteStop> stops = stopRepository
                    .findByOrganizationIdAndBranchIdAndRouteRevisionIdOrderByStopSequenceAsc(
                            orgId, branchId, route.getCurrentRevisionId());
            if (stops.stream().noneMatch(s -> Boolean.TRUE.equals(s.getIsActive()))) {
                throw conflict("Route must have at least one active stop before activation");
            }
        }
        String prev = route.getStatus().name();
        route.setStatus(req.status());
        route.setUpdatedBy(actor.userId());
        TransportRoute saved = routeRepository.saveAndFlush(route);
        recordHistory(orgId, branchId, saved.getId(), saved.getCurrentRevisionId(), "STATUS_CHANGED",
                prev, saved.getStatus().name(),
                req.reason() != null && !req.reason().isBlank() ? req.reason().trim() : "Status updated", actor.userId());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "TRANSPORT_ROUTE_STATUS_UPDATED", "TRANSPORT_ROUTE", saved.getId(),
                "from=" + prev + ",to=" + saved.getStatus());
        return toRouteResponse(saved);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<RouteRevisionResponse> listRevisions(UUID orgId, UUID branchId, UUID routeId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_ROUTE_VIEW");
        requireRoute(orgId, branchId, routeId);
        return revisionRepository.findByOrganizationIdAndBranchIdAndRouteIdOrderByRevisionNumberDesc(
                orgId, branchId, routeId).stream().map(this::toRevisionResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RouteRevisionResponse createRevision(UUID orgId, UUID branchId, UUID routeId, CreateRouteRevisionRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ROUTE_MANAGE",
                ResourceType.TRANSPORT_ROUTE, routeId, false);
        TransportRoute route = requireRoute(orgId, branchId, routeId);
        assertValidDates(req.effectiveFrom(), req.effectiveTo());

        int nextNumber = revisionRepository
                .findFirstByOrganizationIdAndBranchIdAndRouteIdOrderByRevisionNumberDesc(orgId, branchId, routeId)
                .map(r -> r.getRevisionNumber() + 1).orElse(1);

        TransportRouteRevision created = revisionRepository.saveAndFlush(TransportRouteRevision.builder()
                .organizationId(orgId).branchId(branchId).routeId(routeId)
                .revisionNumber(nextNumber)
                .label(trimOrNull(req.label()))
                .summaryNotes(trimOrNull(req.summaryNotes()))
                .seatCapacity(req.seatCapacity())
                .effectiveFrom(req.effectiveFrom()).effectiveTo(req.effectiveTo())
                .status(TransportRouteRevision.Status.DRAFT)
                .createdBy(actor.userId()).build());

        if (Boolean.TRUE.equals(req.copyStopsFromCurrent()) && route.getCurrentRevisionId() != null) {
            List<TransportRouteStop> existing = stopRepository
                    .findByOrganizationIdAndBranchIdAndRouteRevisionIdOrderByStopSequenceAsc(
                            orgId, branchId, route.getCurrentRevisionId());
            for (TransportRouteStop s : existing) {
                stopRepository.saveAndFlush(TransportRouteStop.builder()
                        .organizationId(orgId).branchId(branchId).routeRevisionId(created.getId())
                        .stopSequence(s.getStopSequence()).stopCode(s.getStopCode()).stopName(s.getStopName())
                        .locationLabel(s.getLocationLabel()).address(s.getAddress())
                        .latitude(s.getLatitude()).longitude(s.getLongitude())
                        .pickupEligible(s.getPickupEligible()).dropoffEligible(s.getDropoffEligible())
                        .plannedAmTime(s.getPlannedAmTime()).plannedPmTime(s.getPlannedPmTime())
                        .isActive(s.getIsActive()).build());
            }
        }

        recordHistory(orgId, branchId, routeId, created.getId(), "REVISION_CREATED", null, "DRAFT",
                "Created revision " + nextNumber + " (prior revisions preserved)", actor.userId());
        return toRevisionResponse(created);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RouteRevisionResponse publishRevision(UUID orgId, UUID branchId, UUID routeId, UUID revisionId) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ROUTE_MANAGE",
                ResourceType.TRANSPORT_ROUTE, routeId, false);
        TransportRoute route = requireRoute(orgId, branchId, routeId);
        TransportRouteRevision rev = requireRevision(orgId, branchId, revisionId);
        if (!rev.getRouteId().equals(routeId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Revision does not belong to this route");
        }
        if (rev.getStatus() != TransportRouteRevision.Status.DRAFT) {
            throw conflict("Only DRAFT revisions can be published");
        }
        List<TransportRouteStop> stops = stopRepository
                .findByOrganizationIdAndBranchIdAndRouteRevisionIdOrderByStopSequenceAsc(orgId, branchId, revisionId);
        if (stops.stream().noneMatch(s -> Boolean.TRUE.equals(s.getIsActive()))) {
            throw conflict("Add at least one active stop before publishing a route revision");
        }

        if (route.getCurrentRevisionId() != null && !route.getCurrentRevisionId().equals(revisionId)) {
            revisionRepository.findByIdAndOrganizationIdAndBranchId(route.getCurrentRevisionId(), orgId, branchId)
                    .filter(old -> old.getStatus() == TransportRouteRevision.Status.PUBLISHED)
                    .ifPresent(old -> {
                        old.setStatus(TransportRouteRevision.Status.SUPERSEDED);
                        revisionRepository.saveAndFlush(old);
                    });
        }
        rev.setStatus(TransportRouteRevision.Status.PUBLISHED);
        rev.setPublishedBy(actor.userId());
        rev.setPublishedAt(Instant.now());
        rev = revisionRepository.saveAndFlush(rev);

        route.setCurrentRevisionId(rev.getId());
        route.setSeatCapacity(rev.getSeatCapacity());
        route.setUpdatedBy(actor.userId());
        routeRepository.saveAndFlush(route);

        recordHistory(orgId, branchId, routeId, rev.getId(), "REVISION_PUBLISHED", "DRAFT", "PUBLISHED",
                "Published revision " + rev.getRevisionNumber(), actor.userId());
        outboxService.enqueue(new DomainEventOutboxService.EventEnvelope(
                orgId, branchId, "TRANSPORT", "TRANSPORT_ROUTE_REVISION_PUBLISHED", 1,
                "TRANSPORT_ROUTE_REVISION", rev.getId(), actor.userId(),
                DomainEventOutbox.ActorSource.USER,
                "transport-route-rev-pub:" + rev.getId(), null, Instant.now(),
                "{\"routeId\":\"" + routeId + "\",\"revisionNumber\":" + rev.getRevisionNumber() + "}"
        ));
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "TRANSPORT_ROUTE_REVISION_PUBLISHED", "TRANSPORT_ROUTE_REVISION", rev.getId(),
                "routeId=" + routeId + ",rev=" + rev.getRevisionNumber());
        return toRevisionResponse(rev);
    }

    // ---------------- Ordered Stops ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<RouteStopResponse> listStops(UUID orgId, UUID branchId, UUID revisionId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_ROUTE_VIEW");
        requireRevision(orgId, branchId, revisionId);
        return stopRepository.findByOrganizationIdAndBranchIdAndRouteRevisionIdOrderByStopSequenceAsc(
                orgId, branchId, revisionId).stream().map(this::toStopResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RouteStopResponse addStop(UUID orgId, UUID branchId, UUID revisionId, AddRouteStopRequest req) {
        accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ROUTE_MANAGE", null, null, false);
        TransportRouteRevision rev = requireRevision(orgId, branchId, revisionId);
        if (Boolean.TRUE.equals(rev.getIsLockedByTrip()) || rev.getTripReferenceCount() > 0) {
            throw conflict("This route revision is locked by trips; create a new revision to modify stops");
        }
        boolean pickup = req.pickupEligible() == null || req.pickupEligible();
        boolean dropoff = req.dropoffEligible() == null || req.dropoffEligible();
        if (!pickup && !dropoff) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Stop must be eligible for pickup, drop-off, or both");
        }
        try {
            TransportRouteStop saved = stopRepository.saveAndFlush(TransportRouteStop.builder()
                    .organizationId(orgId).branchId(branchId).routeRevisionId(revisionId)
                    .stopSequence(req.stopSequence())
                    .stopCode(req.stopCode().trim().toUpperCase())
                    .stopName(req.stopName().trim())
                    .locationLabel(trimOrNull(req.locationLabel()))
                    .address(trimOrNull(req.address()))
                    .latitude(req.latitude()).longitude(req.longitude())
                    .pickupEligible(pickup).dropoffEligible(dropoff)
                    .plannedAmTime(req.plannedAmTime()).plannedPmTime(req.plannedPmTime())
                    .isActive(true).build());
            return toStopResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("Duplicate stop sequence or stop code on this route revision");
        }
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RouteStopResponse updateStopStatus(UUID orgId, UUID branchId, UUID stopId, UpdateRouteStopStatusRequest req) {
        accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ROUTE_MANAGE", null, null, false);
        TransportRouteStop stop = stopRepository.findByIdAndOrganizationIdAndBranchId(stopId, orgId, branchId)
                .orElseThrow(() -> notFound("Route stop not found in this branch"));
        TransportRouteRevision rev = requireRevision(orgId, branchId, stop.getRouteRevisionId());
        if (Boolean.TRUE.equals(rev.getIsLockedByTrip()) || rev.getTripReferenceCount() > 0) {
            throw conflict("This route revision is locked by trips; stops cannot be changed");
        }
        stop.setIsActive(req.active());
        return toStopResponse(stopRepository.saveAndFlush(stop));
    }

    // ---------------- Route Schedules ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<RouteScheduleResponse> listSchedules(UUID orgId, UUID branchId, UUID routeId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_ROUTE_VIEW");
        List<TransportRouteSchedule> rows = routeId != null
                ? scheduleRepository.findByOrganizationIdAndBranchIdAndRouteIdOrderByDirectionAscEffectiveFromDesc(
                        orgId, branchId, routeId)
                : scheduleRepository.findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(orgId, branchId);
        return rows.stream().map(this::toScheduleResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RouteScheduleResponse createSchedule(UUID orgId, UUID branchId, CreateRouteScheduleRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ROUTE_MANAGE",
                ResourceType.TRANSPORT_ROUTE, req.routeId(), false);
        assertValidDates(req.effectiveFrom(), req.effectiveTo());
        if (!req.plannedStartTime().isBefore(req.plannedEndTime())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Planned start time must be before end time");
        }
        TransportRoute route = requireRoute(orgId, branchId, req.routeId());
        if (route.getDirectionMode() == TransportRoute.DirectionMode.AM_ONLY
                && req.direction() == TransportRouteSchedule.Direction.PM) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "AM_ONLY route cannot have a PM schedule");
        }
        if (route.getDirectionMode() == TransportRoute.DirectionMode.PM_ONLY
                && req.direction() == TransportRouteSchedule.Direction.AM) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PM_ONLY route cannot have an AM schedule");
        }
        TransportRouteRevision rev = requireRevision(orgId, branchId, req.routeRevisionId());
        if (!rev.getRouteId().equals(route.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Revision does not belong to the selected route");
        }
        calendarRepository.findByIdAndOrganizationIdAndBranchId(req.serviceCalendarId(), orgId, branchId)
                .orElseThrow(() -> notFound("Service calendar not found in this branch"));
        try {
            TransportRouteSchedule saved = scheduleRepository.saveAndFlush(TransportRouteSchedule.builder()
                    .organizationId(orgId).branchId(branchId).routeId(route.getId())
                    .routeRevisionId(rev.getId()).serviceCalendarId(req.serviceCalendarId())
                    .direction(req.direction())
                    .plannedStartTime(req.plannedStartTime()).plannedEndTime(req.plannedEndTime())
                    .effectiveFrom(req.effectiveFrom()).effectiveTo(req.effectiveTo())
                    .status(TransportRouteSchedule.Status.ACTIVE)
                    .notes(trimOrNull(req.notes())).createdBy(actor.userId()).build());
            return toScheduleResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("Overlapping active schedule already exists for this route and direction");
        }
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<HistoryEntryResponse> listRouteHistory(UUID orgId, UUID branchId, UUID routeId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_ROUTE_VIEW");
        requireRoute(orgId, branchId, routeId);
        return historyRepository.findByOrganizationIdAndBranchIdAndRouteIdOrderByRecordedAtDesc(orgId, branchId, routeId)
                .stream().map(h -> new HistoryEntryResponse(h.getId(), h.getEventType(), h.getFromStatus(),
                        h.getToStatus(), h.getSummary(), h.getActorUserId(), h.getRecordedAt())).toList();
    }

    // ---------------- Helpers ----------------

    private TransportRoute requireRoute(UUID orgId, UUID branchId, UUID routeId) {
        return routeRepository.findByIdAndOrganizationIdAndBranchId(routeId, orgId, branchId)
                .orElseThrow(() -> notFound("Transport route not found in this branch"));
    }

    private TransportRouteRevision requireRevision(UUID orgId, UUID branchId, UUID revisionId) {
        return revisionRepository.findByIdAndOrganizationIdAndBranchId(revisionId, orgId, branchId)
                .orElseThrow(() -> notFound("Route revision not found in this branch"));
    }

    private void recordHistory(UUID orgId, UUID branchId, UUID routeId, UUID revisionId,
                               String eventType, String fromStatus, String toStatus, String summary, UUID actorId) {
        historyRepository.saveAndFlush(TransportRouteHistory.builder()
                .organizationId(orgId).branchId(branchId).routeId(routeId).routeRevisionId(revisionId)
                .eventType(eventType).fromStatus(fromStatus).toStatus(toStatus)
                .summary(summary).actorUserId(actorId).build());
    }

    static Short[] normalizeDays(List<Short> rawDays) {
        if (rawDays == null || rawDays.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one operating day (1-7) is required");
        }
        Set<Short> unique = new TreeSet<>();
        for (Short d : rawDays) {
            if (d == null || d < 1 || d > 7) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Operating days must be ISO weekdays 1..7");
            }
            unique.add(d);
        }
        return unique.toArray(Short[]::new);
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

    private ServiceCalendarResponse toCalendarResponse(TransportServiceCalendar c) {
        return new ServiceCalendarResponse(c.getId(), c.getCode(), c.getName(),
                c.getOperatingDays() != null ? Arrays.asList(c.getOperatingDays()) : List.of(),
                c.getEffectiveFrom(), c.getEffectiveTo(),
                c.getExcludedDates() != null ? c.getExcludedDates() : List.of(),
                c.getStatus(), c.getNotes());
    }

    private RouteResponse toRouteResponse(TransportRoute r) {
        return new RouteResponse(r.getId(), r.getBranchId(), r.getProviderId(), r.getCode(), r.getName(),
                r.getDescription(), r.getDirectionMode(), r.getSeatCapacity(), r.getStatus(),
                r.getCurrentRevisionId(), r.getCreatedAt());
    }

    private RouteRevisionResponse toRevisionResponse(TransportRouteRevision rev) {
        return new RouteRevisionResponse(rev.getId(), rev.getRouteId(), rev.getRevisionNumber(),
                rev.getLabel(), rev.getSummaryNotes(), rev.getSeatCapacity(), rev.getEffectiveFrom(),
                rev.getEffectiveTo(), rev.getStatus(), Boolean.TRUE.equals(rev.getIsLockedByTrip()),
                rev.getTripReferenceCount(), rev.getPublishedAt(), rev.getCreatedAt());
    }

    private RouteStopResponse toStopResponse(TransportRouteStop s) {
        return new RouteStopResponse(s.getId(), s.getRouteRevisionId(), s.getStopSequence(), s.getStopCode(),
                s.getStopName(), s.getLocationLabel(), s.getAddress(), s.getLatitude(), s.getLongitude(),
                Boolean.TRUE.equals(s.getPickupEligible()), Boolean.TRUE.equals(s.getDropoffEligible()),
                s.getPlannedAmTime(), s.getPlannedPmTime(), Boolean.TRUE.equals(s.getIsActive()));
    }

    private RouteScheduleResponse toScheduleResponse(TransportRouteSchedule s) {
        return new RouteScheduleResponse(s.getId(), s.getRouteId(), s.getRouteRevisionId(),
                s.getServiceCalendarId(), s.getDirection(), s.getPlannedStartTime(), s.getPlannedEndTime(),
                s.getEffectiveFrom(), s.getEffectiveTo(), s.getStatus(), s.getNotes());
    }
}
