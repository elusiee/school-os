package com.empuci.school_mgt_system.modules.hostel.dto;

import com.empuci.school_mgt_system.modules.hostel.entity.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public final class HostelOperationsDtos {
    private HostelOperationsDtos() {}

    // ---------------- H3 Roll Call ----------------
    public record OpenRollCallRequest(
            @NotNull UUID buildingId,
            @NotNull HostelRollCallSession.SessionType sessionType,
            @NotNull LocalDate sessionDate,
            LocalTime scheduledStart,
            LocalTime scheduledEnd,
            @Size(max = 500) String notes
    ) {}

    public record RecordRollCallEntryRequest(
            @NotNull HostelRollCallEntry.EntryStatus status,
            @Size(max = 500) String notes
    ) {}

    public record CorrectRollCallEntryRequest(
            @NotNull HostelRollCallEntry.EntryStatus status,
            @NotBlank @Size(max = 500) String reason
    ) {}

    public record RollCallSessionResponse(
            UUID id, UUID buildingId, HostelRollCallSession.SessionType sessionType, LocalDate sessionDate,
            LocalTime scheduledStart, LocalTime scheduledEnd, HostelRollCallSession.Status status,
            UUID openedBy, Instant openedAt, UUID closedBy, Instant closedAt, String notes
    ) {}

    public record RollCallEntryResponse(
            UUID id, UUID sessionId, UUID studentProfileId, UUID allocationId,
            HostelRollCallEntry.EntryStatus status, UUID recordedBy, Instant recordedAt, String notes
    ) {}

    public record RollCallHistoryResponse(
            UUID id, UUID entryId, HostelRollCallEntryHistory.Action action,
            HostelRollCallEntry.EntryStatus fromStatus, HostelRollCallEntry.EntryStatus toStatus,
            String reason, UUID actorUserId, Instant createdAt
    ) {}

    // ---------------- H3 Leave / Exeat (pre-D8 approval only) ----------------
    public record CreateLeaveRequest(
            @NotNull UUID studentProfileId,
            @NotNull UUID allocationId,
            @NotNull HostelLeaveRequest.LeaveType leaveType,
            @NotBlank @Size(max = 2000) String reason,
            @Size(max = 250) String destination,
            @Size(max = 50) String contactPhone,
            @NotNull Instant expectedDepartureAt,
            @NotNull Instant expectedReturnAt,
            Boolean guardianAuthRequired,
            Boolean submitImmediately
    ) {}

    public record LeaveGuardianAuthRequest(@NotBlank @Size(max = 150) String authorisedByName, @Size(max = 500) String note) {}
    public record LeaveDecisionRequest(@Size(max = 500) String note) {}

    public record LeaveResponse(
            UUID id, UUID studentProfileId, UUID allocationId, HostelLeaveRequest.LeaveType leaveType,
            String reason, String destination, String contactPhone,
            Instant expectedDepartureAt, Instant expectedReturnAt,
            HostelLeaveRequest.Status status,
            boolean guardianAuthRequired, String guardianAuthorisedByName, Instant guardianAuthorisedAt,
            UUID requestedBy, UUID reviewedBy, Instant reviewedAt,
            UUID approvedBy, Instant approvedAt, String decisionNote,
            boolean gateDepartureDeferredPendingD8,
            Instant createdAt, Instant updatedAt
    ) {}

    // ---------------- H4 Meals & Restricted Dietary ----------------
    public record CreateMealTypeRequest(@NotBlank @Size(max = 40) String code, @NotBlank @Size(max = 100) String name, @Size(max = 300) String description, Integer sortOrder) {}
    public record MealTypeResponse(UUID id, String code, String name, String description, int sortOrder, boolean active) {}

    public record CreateMealScheduleRequest(
            @NotNull UUID mealTypeId, @NotBlank @Size(max = 120) String name,
            @NotNull LocalTime startTime, @NotNull LocalTime endTime,
            @Size(max = 150) String serviceLocation, @Size(max = 32) String daysOfWeek
    ) {}
    public record MealScheduleResponse(UUID id, UUID mealTypeId, String name, LocalTime startTime, LocalTime endTime, String serviceLocation, String daysOfWeek, boolean active) {}

    public record CreateMealPlanRequest(
            @NotBlank @Size(max = 40) String code, @NotBlank @Size(max = 120) String name,
            UUID boardingCategoryId, @Size(max = 500) String description,
            LocalDate effectiveFrom, LocalDate effectiveTo, @NotNull List<UUID> mealTypeIds
    ) {}
    public record MealPlanResponse(UUID id, String code, String name, UUID boardingCategoryId, String description, LocalDate effectiveFrom, LocalDate effectiveTo, boolean active, List<UUID> mealTypeIds) {}

    public record GrantMealEntitlementRequest(
            @NotNull UUID studentProfileId, @NotNull UUID mealPlanId,
            @NotNull LocalDate effectiveFrom, LocalDate effectiveTo, @Size(max = 500) String notes
    ) {}
    public record MealEntitlementResponse(UUID id, UUID studentProfileId, UUID mealPlanId, LocalDate effectiveFrom, LocalDate effectiveTo, boolean active, String notes) {}

    public record RecordMealAttendanceRequest(
            @NotNull UUID studentProfileId, @NotNull UUID mealScheduleId,
            @NotNull LocalDate serviceDate, @NotNull HostelMealAttendanceEvent.Status status,
            @Size(max = 500) String notes
    ) {}
    public record MealAttendanceResponse(UUID id, UUID studentProfileId, UUID mealScheduleId, UUID mealTypeId, LocalDate serviceDate, HostelMealAttendanceEvent.Status status, boolean entitlementVerified, UUID recordedBy, Instant recordedAt, String notes) {}

    public record CreateDietaryRequirementRequest(
            @NotNull UUID studentProfileId,
            @NotNull HostelDietaryRequirement.RequirementType requirementType,
            HostelDietaryRequirement.Severity severity,
            @NotBlank @Size(max = 150) String summary,
            @Size(max = 2000) String details,
            LocalDate effectiveFrom, LocalDate effectiveTo
    ) {}
    public record DietaryRequirementResponse(UUID id, UUID studentProfileId, HostelDietaryRequirement.RequirementType requirementType, HostelDietaryRequirement.Severity severity, String summary, String details, LocalDate effectiveFrom, LocalDate effectiveTo, boolean active, Instant createdAt) {}

    // ---------------- H5 Restricted Welfare & Maintenance ----------------
    public record CreateWelfareCaseRequest(
            UUID studentProfileId, UUID buildingId, UUID roomId,
            @NotBlank @Size(max = 40) String caseType,
            HostelWelfareCase.Severity severity,
            Instant occurredAt, @Size(max = 200) String locationDetail,
            @NotBlank @Size(max = 200) String summary,
            @NotBlank @Size(max = 8000) String narrative,
            @Size(max = 4000) String actionsTaken,
            @Size(max = 4000) String followUpPlan,
            UUID assignedTo, Instant retentionUntil
    ) {}

    public record UpdateWelfareCaseRequest(
            HostelWelfareCase.Status status,
            HostelWelfareCase.Severity severity,
            @Size(max = 4000) String actionsTaken,
            @Size(max = 4000) String followUpPlan,
            UUID assignedTo,
            @Size(max = 500) String note
    ) {}

    public record WelfareCaseSummaryResponse(UUID id, String caseReference, UUID studentProfileId, UUID buildingId, String caseType, HostelWelfareCase.Severity severity, HostelWelfareCase.Status status, Instant occurredAt, String summary, Instant createdAt) {}
    public record WelfareCaseDetailResponse(UUID id, String caseReference, UUID studentProfileId, UUID buildingId, UUID roomId, String caseType, HostelWelfareCase.Severity severity, HostelWelfareCase.Status status, Instant occurredAt, String locationDetail, String summary, String narrative, String actionsTaken, String followUpPlan, UUID assignedTo, UUID createdBy, UUID closedBy, Instant closedAt, Instant retentionUntil, Instant createdAt, Instant updatedAt) {}

    public record CreateInspectionRequest(@NotNull UUID buildingId, UUID roomId, UUID bedId, @NotBlank @Size(max = 40) String inspectionType, @NotNull HostelInspection.Outcome outcome, @Size(max = 2000) String findings) {}
    public record InspectionResponse(UUID id, UUID buildingId, UUID roomId, UUID bedId, String inspectionType, HostelInspection.Outcome outcome, String findings, UUID inspectedBy, Instant inspectedAt) {}

    public record CreateMaintenanceRequest(
            @NotNull UUID buildingId, UUID roomId, UUID bedId,
            @NotBlank @Size(max = 150) String title,
            @NotBlank @Size(max = 4000) String description,
            HostelMaintenanceRequest.Priority priority,
            Boolean blocksCapacity,
            BigDecimal estimatedCost
    ) {}

    public record UpdateMaintenanceRequest(
            HostelMaintenanceRequest.Status status,
            UUID assignedTo,
            BigDecimal actualCost,
            @Size(max = 2000) String resolutionNotes,
            Boolean clearForUse
    ) {}

    public record MaintenanceResponse(UUID id, UUID buildingId, UUID roomId, UUID bedId, String title, String description, HostelMaintenanceRequest.Priority priority, HostelMaintenanceRequest.Status status, boolean blocksCapacity, UUID reportedBy, UUID assignedTo, BigDecimal estimatedCost, BigDecimal actualCost, String resolutionNotes, boolean clearedForUse, UUID clearedBy, Instant clearedAt, Instant createdAt, Instant updatedAt) {}
}
