package com.empuci.school_mgt_system.modules.hostel.dto;

import com.empuci.school_mgt_system.modules.hostel.enums.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class HostelDtos {

    private HostelDtos() {}

    // ---------------- Facility requests ----------------

    public record CreateBuildingRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 40) String code,
            HostelGenderPolicy genderPolicy,
            @Size(max = 60) String categoryLabel,
            @Size(max = 2000) String description,
            @Size(max = 500) String accessibilityNotes,
            LocalDate effectiveFrom,
            LocalDate effectiveTo
    ) {}

    public record UpdateBuildingRequest(
            @NotBlank @Size(max = 150) String name,
            HostelGenderPolicy genderPolicy,
            @Size(max = 60) String categoryLabel,
            @Size(max = 2000) String description,
            @Size(max = 500) String accessibilityNotes,
            Boolean active,
            LocalDate effectiveFrom,
            LocalDate effectiveTo
    ) {}

    public record CreateBlockRequest(
            @NotNull UUID buildingId,
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 40) String code,
            @Size(max = 500) String description
    ) {}

    public record CreateFloorRequest(
            @NotNull UUID blockId,
            @NotBlank @Size(max = 100) String name,
            @NotNull Integer floorNumber
    ) {}

    public record CreateRoomRequest(
            @NotNull UUID floorId,
            @NotBlank @Size(max = 40) String roomNumber,
            @Size(max = 40) String roomType,
            HostelGenderPolicy genderPolicy,
            @Min(0) Integer declaredCapacity,
            Boolean accessible,
            @Size(max = 500) String notes
    ) {}

    public record UpdateRoomStatusRequest(
            @NotNull RoomOperationalStatus operationalStatus,
            @Size(max = 500) String notes
    ) {}

    public record CreateBedRequest(
            @NotNull UUID roomId,
            @NotBlank @Size(max = 40) String bedCode,
            @Size(max = 100) String bedLabel,
            Boolean accessible,
            @Size(max = 500) String notes
    ) {}

    public record UpdateBedStatusRequest(
            @NotNull BedStatus status,
            @Size(max = 500) String notes
    ) {}

    public record CreateStaffAssignmentRequest(
            @NotNull UUID userId,
            @NotNull UUID buildingId,
            UUID blockId,
            @NotNull HostelStaffRoleLabel roleLabel,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo,
            @Size(max = 500) String notes
    ) {}

    // ---------------- Facility responses ----------------

    public record BuildingResponse(
            UUID id, UUID branchId, String name, String code, HostelGenderPolicy genderPolicy,
            String categoryLabel, String description, String accessibilityNotes, boolean active,
            LocalDate effectiveFrom, LocalDate effectiveTo,
            long totalBeds, long usableBeds, long occupiedBeds, long reservedBeds, long availableBeds
    ) {}

    public record BlockResponse(UUID id, UUID buildingId, String name, String code, String description, boolean active) {}

    public record FloorResponse(UUID id, UUID blockId, String name, int floorNumber, boolean active) {}

    public record RoomResponse(
            UUID id, UUID buildingId, UUID blockId, UUID floorId, String roomNumber, String roomType,
            HostelGenderPolicy genderPolicy, int declaredCapacity, boolean accessible,
            RoomOperationalStatus operationalStatus, String notes,
            long totalBeds, long usableBeds, long occupiedBeds, long reservedBeds, long availableBeds
    ) {}

    public record BedResponse(
            UUID id, UUID roomId, String bedCode, String bedLabel, BedStatus status,
            boolean accessible, String notes, long version
    ) {}

    public record StaffAssignmentResponse(
            UUID id, UUID userId, String userName, UUID buildingId, UUID blockId,
            HostelStaffRoleLabel roleLabel, LocalDate effectiveFrom, LocalDate effectiveTo,
            boolean active, String notes
    ) {}

    public record FacilityCapacitySummary(
            UUID branchId, long buildings, long rooms,
            long totalBeds, long usableBeds, long occupiedBeds, long reservedBeds,
            long availableBeds, long maintenanceBeds, long outOfServiceBeds,
            long activeAllocations
    ) {}

    // ---------------- Boarding category & allocation DTOs ----------------

    public record CreateBoardingCategoryRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 120) String name,
            @NotNull BoardingCategoryType categoryType,
            @Size(max = 500) String description,
            Boolean requiresGuardianAuthorisation,
            Boolean requiresPlannedEndDate,
            @Min(1) Integer maxDurationDays,
            Boolean branchScoped
    ) {}

    public record BoardingCategoryResponse(
            UUID id, UUID branchId, String code, String name, BoardingCategoryType categoryType,
            String description, boolean requiresGuardianAuthorisation, boolean requiresPlannedEndDate,
            Integer maxDurationDays, boolean active
    ) {}

    public record CreateAllocationRequest(
            @NotNull UUID studentProfileId,
            @NotNull UUID boardingCategoryId,
            @NotNull UUID bedId,
            UUID academicSessionId,
            UUID termId,
            @NotNull LocalDate effectiveStartDate,
            LocalDate plannedEndDate,
            Boolean submitImmediately,
            @Size(max = 1000) String reason
    ) {}

    public record GuardianAuthorisationRequest(
            @NotBlank @Size(max = 150) String authorisedByName,
            @Size(max = 500) String note
    ) {}

    public record ReasonRequest(
            @NotBlank @Size(max = 1000) String reason
    ) {}

    public record ExtendAllocationRequest(
            @NotNull LocalDate newPlannedEndDate,
            @NotBlank @Size(max = 1000) String reason
    ) {}

    public record EndAllocationRequest(
            @NotNull LocalDate actualEndDate,
            @NotBlank @Size(max = 1000) String reason
    ) {}

    public record TransferAllocationRequest(
            @NotNull UUID targetBedId,
            @NotNull LocalDate transferDate,
            @NotBlank @Size(max = 1000) String reason
    ) {}

    public record AllocationResponse(
            UUID id, UUID branchId, UUID studentProfileId, String studentName, String admissionNumber,
            UUID boardingCategoryId, String categoryName, BoardingCategoryType categoryType,
            UUID buildingId, String buildingName, UUID roomId, String roomNumber, UUID bedId, String bedCode,
            UUID academicSessionId, UUID termId,
            LocalDate effectiveStartDate, LocalDate plannedEndDate, LocalDate actualEndDate,
            BoardingAllocationStatus status,
            boolean guardianAuthRequired, String guardianAuthorisedByName, Instant guardianAuthorisedAt,
            UUID requestedBy, UUID approvedBy, Instant approvedAt,
            UUID endedBy, Instant endedAt, String reason, String endReason,
            Instant createdAt, Instant updatedAt
    ) {}

    public record AllocationHistoryResponse(
            UUID id, UUID allocationId, BoardingAllocationHistoryAction action,
            BoardingAllocationStatus fromStatus, BoardingAllocationStatus toStatus,
            UUID fromBedId, UUID toBedId, LocalDate effectiveDate,
            String reason, UUID actorUserId, String details, Instant createdAt
    ) {}

    public record TransferResponse(
            UUID id, UUID studentProfileId, UUID fromAllocationId, UUID toAllocationId,
            UUID fromBedId, UUID toBedId, LocalDate transferDate, String reason,
            UUID transferredBy, Instant createdAt
    ) {}
}
