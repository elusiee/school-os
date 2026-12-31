package com.empuci.school_mgt_system.modules.transport.dto;

import com.empuci.school_mgt_system.modules.transport.entity.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

public final class TransportFoundationDtos {

    private TransportFoundationDtos() {}

    // ---------------- Summary ----------------
    public record TransportFoundationSummary(
            UUID branchId,
            long providers,
            long activeContracts,
            long vehicles,
            long activeVehicles,
            long unavailableVehicles,
            long activeStaffProfiles,
            long activeStaffAssignments,
            long registeredGpsDevices
    ) {}

    // ---------------- Providers & Contracts ----------------
    public record CreateProviderRequest(
            @NotBlank String code,
            @NotBlank String name,
            @NotNull TransportProvider.OwnershipMode ownershipMode,
            String contactName,
            String contactEmail,
            String contactPhone,
            String address,
            String registrationRef,
            String notes
    ) {}

    public record UpdateProviderStatusRequest(
            @NotNull TransportProvider.Status status,
            String reason
    ) {}

    public record LinkProviderBranchRequest(
            @NotNull UUID providerId,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo,
            String notes
    ) {}

    public record CreateContractRequest(
            UUID branchId,
            @NotNull UUID providerId,
            @NotBlank String contractReference,
            @NotBlank String title,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo,
            LocalDate renewalDate,
            @Min(0) Integer renewalNoticeDays,
            String serviceScopeNotes
    ) {}

    public record UpdateContractStatusRequest(
            @NotNull TransportProviderContract.Status status,
            String reason
    ) {}

    public record ProviderResponse(
            UUID id, String code, String name, TransportProvider.OwnershipMode ownershipMode,
            TransportProvider.Status status, String contactName, String contactEmail,
            String contactPhone, String address, String registrationRef, String notes,
            Instant createdAt
    ) {}

    public record ProviderBranchResponse(
            UUID id, UUID branchId, UUID providerId, TransportProviderBranch.Status status,
            LocalDate effectiveFrom, LocalDate effectiveTo, String notes
    ) {}

    public record ContractResponse(
            UUID id, UUID branchId, UUID providerId, String contractReference, String title,
            TransportProviderContract.Status status, LocalDate effectiveFrom, LocalDate effectiveTo,
            LocalDate renewalDate, Integer renewalNoticeDays, String serviceScopeNotes,
            UUID documentAttachmentId, Instant createdAt
    ) {}

    // ---------------- Fleet & Vehicles ----------------
    public record CreateVehicleRequest(
            @NotNull TransportVehicle.OwnershipType ownershipType,
            UUID providerId,
            @NotBlank String registrationNumber,
            String fleetCode,
            String vinOrChassis,
            String make,
            String model,
            Integer modelYear,
            @NotNull TransportVehicle.VehicleType vehicleType,
            @NotNull @Min(1) Integer seatingCapacity,
            Boolean accessible,
            TransportVehicle.FuelType fuelType,
            String notes
    ) {}

    public record UpdateVehicleStatusRequest(
            @NotNull TransportVehicle.Status status,
            String reason
    ) {}

    public record CreateVehicleAssignmentRequest(
            @NotNull UUID vehicleId,
            UUID providerId,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo,
            String reason
    ) {}

    public record EndAssignmentRequest(
            LocalDate effectiveTo,
            String reason
    ) {}

    public record CreateVehicleDocumentRequest(
            @NotNull UUID vehicleId,
            @NotNull TransportVehicleDocument.DocType docType,
            String documentNumber,
            String issuingAuthority,
            LocalDate issuedDate,
            LocalDate expiryDate,
            TransportVehicleDocument.VerificationStatus verificationStatus,
            String notes
    ) {}

    public record RecordInspectionRequest(
            @NotNull UUID vehicleId,
            @NotNull TransportVehicleInspection.InspectionType inspectionType,
            @NotNull TransportVehicleInspection.Result result,
            Integer odometerKm,
            LocalDate nextDueDate,
            Boolean blocksOperation,
            String findings
    ) {}

    public record CreateMaintenanceRequest(
            @NotNull UUID vehicleId,
            @NotNull TransportVehicleMaintenanceRecord.MaintenanceType maintenanceType,
            TransportVehicleMaintenanceRecord.Severity severity,
            Boolean blocksOperation,
            @NotBlank String summary,
            String details,
            LocalDate scheduledDate
    ) {}

    public record UpdateMaintenanceRequest(
            @NotNull TransportVehicleMaintenanceRecord.Status status,
            Boolean clearForUse,
            String resolutionNotes
    ) {}

    public record VehicleResponse(
            UUID id, UUID homeBranchId, TransportVehicle.OwnershipType ownershipType, UUID providerId,
            String registrationNumber, String fleetCode, String vinOrChassis, String make, String model,
            Integer modelYear, TransportVehicle.VehicleType vehicleType, int seatingCapacity,
            boolean accessible, TransportVehicle.FuelType fuelType, TransportVehicle.Status status,
            String notes, Instant createdAt
    ) {}

    public record VehicleAssignmentResponse(
            UUID id, UUID branchId, UUID providerId, UUID vehicleId,
            TransportVehicleAssignment.Status status, LocalDate effectiveFrom, LocalDate effectiveTo,
            String reason
    ) {}

    public record VehicleDocumentResponse(
            UUID id, UUID vehicleId, TransportVehicleDocument.DocType docType, String documentNumber,
            String issuingAuthority, LocalDate issuedDate, LocalDate expiryDate,
            TransportVehicleDocument.VerificationStatus verificationStatus, UUID attachmentId, String notes
    ) {}

    public record InspectionResponse(
            UUID id, UUID vehicleId, TransportVehicleInspection.InspectionType inspectionType,
            TransportVehicleInspection.Result result, Instant inspectedAt, UUID inspectorUserId,
            Integer odometerKm, LocalDate nextDueDate, boolean blocksOperation, String findings
    ) {}

    public record MaintenanceResponse(
            UUID id, UUID vehicleId, TransportVehicleMaintenanceRecord.MaintenanceType maintenanceType,
            TransportVehicleMaintenanceRecord.Severity severity,
            TransportVehicleMaintenanceRecord.Status status, boolean blocksOperation,
            boolean clearedForUse, String summary, String details, LocalDate scheduledDate,
            Instant completedAt, Instant clearedAt, String resolutionNotes, Instant createdAt
    ) {}

    // ---------------- Staff, Credentials & Assignments ----------------
    public record CreateStaffProfileRequest(
            @NotNull UUID userId,
            @NotNull TransportStaffProfile.StaffRoleType staffRoleType,
            @NotNull TransportStaffProfile.EmploymentType employmentType,
            UUID providerId,
            String employeeReference,
            String emergencyContactName,
            String emergencyContactPhone,
            String notes
    ) {}

    public record UpdateStaffStatusRequest(
            @NotNull TransportStaffProfile.Status status,
            String reason
    ) {}

    public record CreateStaffCredentialRequest(
            @NotNull TransportStaffCredential.CredentialType credentialType,
            String issuingJurisdiction,
            String credentialNumberMasked,
            LocalDate issuedDate,
            LocalDate expiryDate,
            Boolean isMandatory,
            TransportStaffCredential.VerificationStatus verificationStatus,
            String verificationNotes
    ) {}

    public record UpdateCredentialStatusRequest(
            @NotNull TransportStaffCredential.VerificationStatus verificationStatus,
            String verificationNotes
    ) {}

    public record CreateStaffAssignmentRequest(
            @NotNull UUID staffProfileId,
            UUID providerId,
            UUID vehicleId,
            @NotNull TransportStaffAssignment.AssignmentRole assignmentRole,
            Boolean isTemporary,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo,
            String reason
    ) {}

    public record StaffProfileResponse(
            UUID id, UUID userId, String userDisplayName, UUID homeBranchId,
            TransportStaffProfile.StaffRoleType staffRoleType,
            TransportStaffProfile.EmploymentType employmentType,
            UUID providerId, TransportStaffProfile.Status status,
            boolean userActive, String employeeReference,
            String emergencyContactName, String emergencyContactPhone, Instant createdAt
    ) {}

    public record StaffCredentialResponse(
            UUID id, UUID staffProfileId, TransportStaffCredential.CredentialType credentialType,
            String issuingJurisdiction, String credentialNumberMasked,
            LocalDate issuedDate, LocalDate expiryDate, boolean mandatory,
            TransportStaffCredential.VerificationStatus verificationStatus,
            UUID attachmentId, Instant verifiedAt, String verificationNotes
    ) {}

    public record StaffAssignmentResponse(
            UUID id, UUID branchId, UUID providerId, UUID staffProfileId, UUID vehicleId,
            TransportStaffAssignment.AssignmentRole assignmentRole, boolean temporary,
            TransportStaffAssignment.Status status, LocalDate effectiveFrom, LocalDate effectiveTo,
            String reason
    ) {}

    // ---------------- Provider-Independent GPS Metadata ----------------
    public record RegisterGpsDeviceRequest(
            UUID branchId,
            UUID providerId,
            @NotNull TransportGpsDevice.DeviceType deviceType,
            String vendorCode,
            @NotBlank String deviceIdentifier,
            @NotBlank String label,
            String credentialKeyId,
            Map<String, Object> metadata
    ) {}

    public record UpdateGpsDeviceStatusRequest(
            @NotNull TransportGpsDevice.Status status,
            String reason
    ) {}

    public record BindGpsDeviceRequest(
            @NotNull UUID vehicleId,
            @NotNull UUID gpsDeviceId,
            Boolean isPrimary,
            @NotNull LocalDate effectiveFrom,
            LocalDate effectiveTo,
            String notes
    ) {}

    public record GpsDeviceResponse(
            UUID id, UUID branchId, UUID providerId, TransportGpsDevice.DeviceType deviceType,
            String vendorCode, String deviceIdentifier, String label, String credentialKeyId,
            TransportGpsDevice.Status status, Map<String, Object> metadata, Instant createdAt
    ) {}

    public record VehicleGpsAssignmentResponse(
            UUID id, UUID branchId, UUID vehicleId, UUID gpsDeviceId, boolean primary,
            TransportVehicleGpsAssignment.Status status, LocalDate effectiveFrom,
            LocalDate effectiveTo, String notes
    ) {}

    // ---------------- Shared History ----------------
    public record HistoryEntryResponse(
            UUID id, String eventType, String fromStatus, String toStatus,
            String summary, UUID actorUserId, Instant recordedAt
    ) {}
}
