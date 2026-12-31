package com.empuci.school_mgt_system.modules.transport.dto;

import com.empuci.school_mgt_system.modules.transport.entity.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public final class TransportRouteAndAllocationDtos {

    private TransportRouteAndAllocationDtos() {}

    // ---------------- Service Calendars ----------------
    public record CreateServiceCalendarRequest(
            @NotBlank String code,
            @NotBlank String name,
            @NotEmpty List<Short> operatingDays,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo,
            List<String> excludedDates,
            String notes
    ) {}

    public record ServiceCalendarResponse(
            UUID id, String code, String name, List<Short> operatingDays,
            LocalDate effectiveFrom, LocalDate effectiveTo, List<String> excludedDates,
            TransportServiceCalendar.Status status, String notes
    ) {}

    // ---------------- Routes, Revisions, Stops & Schedules ----------------
    public record CreateRouteRequest(
            UUID providerId,
            @NotBlank String code,
            @NotBlank String name,
            String description,
            @NotNull TransportRoute.DirectionMode directionMode,
            @NotNull @Min(1) Integer seatCapacity,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo
    ) {}

    public record UpdateRouteStatusRequest(
            @NotNull TransportRoute.Status status,
            String reason
    ) {}

    public record CreateRouteRevisionRequest(
            String label,
            String summaryNotes,
            @NotNull @Min(1) Integer seatCapacity,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo,
            Boolean copyStopsFromCurrent
    ) {}

    public record AddRouteStopRequest(
            @NotNull @Min(1) Integer stopSequence,
            @NotBlank String stopCode,
            @NotBlank String stopName,
            String locationLabel,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            Boolean pickupEligible,
            Boolean dropoffEligible,
            LocalTime plannedAmTime,
            LocalTime plannedPmTime
    ) {}

    public record UpdateRouteStopStatusRequest(
            @NotNull Boolean active
    ) {}

    public record CreateRouteScheduleRequest(
            @NotNull UUID routeId,
            @NotNull UUID routeRevisionId,
            @NotNull UUID serviceCalendarId,
            @NotNull TransportRouteSchedule.Direction direction,
            @NotNull LocalTime plannedStartTime,
            @NotNull LocalTime plannedEndTime,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo,
            String notes
    ) {}

    public record RouteResponse(
            UUID id, UUID branchId, UUID providerId, String code, String name, String description,
            TransportRoute.DirectionMode directionMode, int seatCapacity,
            TransportRoute.Status status, UUID currentRevisionId, Instant createdAt
    ) {}

    public record RouteRevisionResponse(
            UUID id, UUID routeId, int revisionNumber, String label, String summaryNotes,
            int seatCapacity, LocalDate effectiveFrom, LocalDate effectiveTo,
            TransportRouteRevision.Status status, boolean lockedByTrip, int tripReferenceCount,
            Instant publishedAt, Instant createdAt
    ) {}

    public record RouteStopResponse(
            UUID id, UUID routeRevisionId, int stopSequence, String stopCode, String stopName,
            String locationLabel, String address, BigDecimal latitude, BigDecimal longitude,
            boolean pickupEligible, boolean dropoffEligible, LocalTime plannedAmTime,
            LocalTime plannedPmTime, boolean active
    ) {}

    public record RouteScheduleResponse(
            UUID id, UUID routeId, UUID routeRevisionId, UUID serviceCalendarId,
            TransportRouteSchedule.Direction direction, LocalTime plannedStartTime,
            LocalTime plannedEndTime, LocalDate effectiveFrom, LocalDate effectiveTo,
            TransportRouteSchedule.Status status, String notes
    ) {}

    // ---------------- Student Allocations (AM/PM independent legs) ----------------
    public record AllocationLegInput(
            @NotNull TransportStudentAllocation.Direction direction,
            @NotNull UUID routeId,
            UUID routeRevisionId,
            UUID pickupStopId,
            UUID dropoffStopId,
            @NotEmpty List<Short> serviceDays
    ) {}

    public record CreateAllocationRequest(
            @NotNull UUID studentProfileId,
            @NotNull TransportStudentAllocation.ServicePattern servicePattern,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo,
            Boolean isTemporary,
            String overrideReason,
            String idempotencyKey,
            @NotEmpty @Valid List<AllocationLegInput> legs
    ) {}

    public record AllocationDecisionRequest(
            String decisionNotes,
            String idempotencyKey
    ) {}

    public record CancelAllocationRequest(
            LocalDate endDate,
            String reason
    ) {}

    public record AllocationResponse(
            UUID id, UUID allocationGroupId, UUID studentProfileId, String studentName,
            UUID routeId, String routeCode, String routeName, UUID routeRevisionId,
            TransportStudentAllocation.Direction direction,
            TransportStudentAllocation.ServicePattern servicePattern,
            UUID pickupStopId, String pickupStopName,
            UUID dropoffStopId, String dropoffStopName,
            List<Short> serviceDays, LocalDate effectiveFrom, LocalDate effectiveTo,
            boolean temporary, String overrideReason,
            TransportStudentAllocation.Status status,
            TransportStudentAllocation.RequestSource requestedBySource,
            UUID requestedBy, UUID approvedBy, Instant approvedAt,
            String decisionNotes, Instant createdAt
    ) {}

    /** Parent-safe linked-child DTO — excludes other students, staff IDs, and internal notes. */
    public record ParentAllocationView(
            UUID id, UUID studentProfileId, String routeName,
            TransportStudentAllocation.Direction direction,
            TransportStudentAllocation.ServicePattern servicePattern,
            String pickupStopName, String dropoffStopName,
            List<Short> serviceDays, LocalDate effectiveFrom, LocalDate effectiveTo,
            boolean temporary, TransportStudentAllocation.Status status,
            TransportStudentAllocation.RequestSource requestedBySource
    ) {}

    public record RouteCapacitySnapshot(
            UUID routeId, TransportStudentAllocation.Direction direction,
            int seatCapacity, int peakOccupied, int availableSeats
    ) {}

    /** Parent-safe route lookup item (excludes provider, capacity, and internal notes). */
    public record ParentRouteOption(
            UUID id, String code, String name, TransportRoute.DirectionMode directionMode
    ) {}

    /** Parent-safe active stop lookup item for a linked child's branch route. */
    public record ParentStopOption(
            UUID id, int stopSequence, String stopName, boolean pickupEligible, boolean dropoffEligible
    ) {}
}
