package com.empuci.school_mgt_system.modules.transport.controller;

import com.empuci.school_mgt_system.modules.media.service.RestrictedAttachmentService;
import com.empuci.school_mgt_system.modules.transport.dto.TransportFoundationDtos.*;
import com.empuci.school_mgt_system.modules.transport.service.TransportProviderAndFleetService;
import com.empuci.school_mgt_system.modules.transport.service.TransportStaffAndGpsService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * Phase E — Transportation Foundation (T1) API.
 * Mounted under /{schoolSlug}/api/v1/transport via WebConfig.
 * Excludes routes, stops, allocations, trips, manifests, passenger scans, and GPS telemetry ingestion.
 */
@RestController
@RequestMapping("/transport")
@RequiredArgsConstructor
public class TransportFoundationController {

    private final TransportProviderAndFleetService providerAndFleetService;
    private final TransportStaffAndGpsService staffAndGpsService;

    @GetMapping("/summary")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_VIEW')")
    public ResponseEntity<TransportFoundationSummary> summary() {
        return ResponseEntity.ok(providerAndFleetService.summary(requireOrg(), requireBranch()));
    }

    // ---------------- Providers & Contracts ----------------

    @GetMapping("/providers")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_PROVIDER_VIEW')")
    public ResponseEntity<List<ProviderResponse>> listProviders() {
        return ResponseEntity.ok(providerAndFleetService.listProviders(requireOrg(), requireBranch()));
    }

    @PostMapping("/providers")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_PROVIDER_MANAGE')")
    public ResponseEntity<ProviderResponse> createProvider(@Valid @RequestBody CreateProviderRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(providerAndFleetService.createProvider(requireOrg(), requireBranch(), req));
    }

    @PatchMapping("/providers/{providerId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_PROVIDER_MANAGE')")
    public ResponseEntity<ProviderResponse> updateProviderStatus(
            @PathVariable UUID providerId, @Valid @RequestBody UpdateProviderStatusRequest req) {
        return ResponseEntity.ok(providerAndFleetService.updateProviderStatus(requireOrg(), requireBranch(), providerId, req));
    }

    @GetMapping("/provider-branches")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_PROVIDER_VIEW')")
    public ResponseEntity<List<ProviderBranchResponse>> listProviderBranches() {
        return ResponseEntity.ok(providerAndFleetService.listProviderBranches(requireOrg(), requireBranch()));
    }

    @PostMapping("/provider-branches")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_PROVIDER_MANAGE')")
    public ResponseEntity<ProviderBranchResponse> linkProviderBranch(@Valid @RequestBody LinkProviderBranchRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(providerAndFleetService.linkProviderToBranch(requireOrg(), requireBranch(), req));
    }

    @GetMapping("/providers/{providerId}/contracts")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_PROVIDER_VIEW')")
    public ResponseEntity<List<ContractResponse>> listContracts(@PathVariable UUID providerId) {
        return ResponseEntity.ok(providerAndFleetService.listContracts(requireOrg(), requireBranch(), providerId));
    }

    @PostMapping("/contracts")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_PROVIDER_MANAGE')")
    public ResponseEntity<ContractResponse> createContract(@Valid @RequestBody CreateContractRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(providerAndFleetService.createContract(requireOrg(), requireBranch(), req));
    }

    @PatchMapping("/contracts/{contractId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_PROVIDER_MANAGE')")
    public ResponseEntity<ContractResponse> updateContractStatus(
            @PathVariable UUID contractId, @Valid @RequestBody UpdateContractStatusRequest req) {
        return ResponseEntity.ok(providerAndFleetService.updateContractStatus(requireOrg(), requireBranch(), contractId, req));
    }

    @PostMapping(value = "/contracts/{contractId}/document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_PROVIDER_MANAGE')")
    public ResponseEntity<ContractResponse> uploadContractDoc(
            @PathVariable UUID contractId, @RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(providerAndFleetService.uploadContractDocument(requireOrg(), requireBranch(), contractId, file));
    }

    @GetMapping("/providers/{providerId}/history")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_PROVIDER_VIEW')")
    public ResponseEntity<List<HistoryEntryResponse>> listProviderHistory(@PathVariable UUID providerId) {
        return ResponseEntity.ok(providerAndFleetService.listProviderHistory(requireOrg(), requireBranch(), providerId));
    }

    // ---------------- Vehicles, Assignments, Documents, Inspections, Maintenance ----------------

    @GetMapping("/vehicles")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_VIEW')")
    public ResponseEntity<List<VehicleResponse>> listVehicles() {
        return ResponseEntity.ok(providerAndFleetService.listVehicles(requireOrg(), requireBranch()));
    }

    @PostMapping("/vehicles")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_MANAGE')")
    public ResponseEntity<VehicleResponse> createVehicle(@Valid @RequestBody CreateVehicleRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(providerAndFleetService.createVehicle(requireOrg(), requireBranch(), req));
    }

    @PatchMapping("/vehicles/{vehicleId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_MANAGE')")
    public ResponseEntity<VehicleResponse> updateVehicleStatus(
            @PathVariable UUID vehicleId, @Valid @RequestBody UpdateVehicleStatusRequest req) {
        return ResponseEntity.ok(providerAndFleetService.updateVehicleStatus(requireOrg(), requireBranch(), vehicleId, req));
    }

    @GetMapping("/vehicle-assignments")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_VIEW')")
    public ResponseEntity<List<VehicleAssignmentResponse>> listVehicleAssignments() {
        return ResponseEntity.ok(providerAndFleetService.listVehicleAssignments(requireOrg(), requireBranch()));
    }

    @PostMapping("/vehicle-assignments")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ASSIGNMENT_MANAGE')")
    public ResponseEntity<VehicleAssignmentResponse> createVehicleAssignment(
            @Valid @RequestBody CreateVehicleAssignmentRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(providerAndFleetService.createVehicleAssignment(requireOrg(), requireBranch(), req));
    }

    @PatchMapping("/vehicle-assignments/{assignmentId}/end")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ASSIGNMENT_MANAGE')")
    public ResponseEntity<VehicleAssignmentResponse> endVehicleAssignment(
            @PathVariable UUID assignmentId, @RequestBody(required = false) EndAssignmentRequest req) {
        return ResponseEntity.ok(providerAndFleetService.endVehicleAssignment(
                requireOrg(), requireBranch(), assignmentId, req != null ? req : new EndAssignmentRequest(null, null)));
    }

    @GetMapping("/vehicles/{vehicleId}/documents")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_VIEW')")
    public ResponseEntity<List<VehicleDocumentResponse>> listVehicleDocs(@PathVariable UUID vehicleId) {
        return ResponseEntity.ok(providerAndFleetService.listVehicleDocuments(requireOrg(), requireBranch(), vehicleId));
    }

    @PostMapping("/vehicle-documents")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_MANAGE')")
    public ResponseEntity<VehicleDocumentResponse> createVehicleDoc(@Valid @RequestBody CreateVehicleDocumentRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(providerAndFleetService.createVehicleDocument(requireOrg(), requireBranch(), req));
    }

    @PostMapping(value = "/vehicle-documents/{docId}/attachment", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_MANAGE')")
    public ResponseEntity<VehicleDocumentResponse> uploadVehicleDocAttachment(
            @PathVariable UUID docId, @RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(providerAndFleetService.uploadVehicleDocumentAttachment(requireOrg(), requireBranch(), docId, file));
    }

    @GetMapping("/vehicle-documents/{docId}/attachment")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_VIEW')")
    public ResponseEntity<byte[]> downloadVehicleDocAttachment(@PathVariable UUID docId) {
        RestrictedAttachmentService.RestrictedContent c =
                providerAndFleetService.downloadVehicleDocumentAttachment(requireOrg(), requireBranch(), docId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store, private")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(c.fileName()).build().toString())
                .contentType(MediaType.parseMediaType(c.contentType()))
                .body(c.bytes());
    }

    @GetMapping("/inspections")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_VIEW')")
    public ResponseEntity<List<InspectionResponse>> listInspections(@RequestParam(required = false) UUID vehicleId) {
        return ResponseEntity.ok(providerAndFleetService.listInspections(requireOrg(), requireBranch(), vehicleId));
    }

    @PostMapping("/inspections")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_INSPECT')")
    public ResponseEntity<InspectionResponse> recordInspection(@Valid @RequestBody RecordInspectionRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(providerAndFleetService.recordInspection(requireOrg(), requireBranch(), req));
    }

    @GetMapping("/maintenance")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_VIEW')")
    public ResponseEntity<List<MaintenanceResponse>> listMaintenance(@RequestParam(required = false) UUID vehicleId) {
        return ResponseEntity.ok(providerAndFleetService.listMaintenance(requireOrg(), requireBranch(), vehicleId));
    }

    @PostMapping("/maintenance")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_MAINTENANCE_MANAGE')")
    public ResponseEntity<MaintenanceResponse> createMaintenance(@Valid @RequestBody CreateMaintenanceRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(providerAndFleetService.createMaintenance(requireOrg(), requireBranch(), req));
    }

    @PatchMapping("/maintenance/{maintenanceId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_MAINTENANCE_MANAGE')")
    public ResponseEntity<MaintenanceResponse> updateMaintenance(
            @PathVariable UUID maintenanceId, @Valid @RequestBody UpdateMaintenanceRequest req) {
        return ResponseEntity.ok(providerAndFleetService.updateMaintenance(requireOrg(), requireBranch(), maintenanceId, req));
    }

    @GetMapping("/vehicles/{vehicleId}/history")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_VIEW')")
    public ResponseEntity<List<HistoryEntryResponse>> listVehicleHistory(@PathVariable UUID vehicleId) {
        return ResponseEntity.ok(providerAndFleetService.listVehicleHistory(requireOrg(), requireBranch(), vehicleId));
    }

    // ---------------- Staff, Credentials & Assignments ----------------

    @GetMapping("/staff")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_STAFF_VIEW')")
    public ResponseEntity<List<StaffProfileResponse>> listStaff() {
        return ResponseEntity.ok(staffAndGpsService.listStaffProfiles(requireOrg(), requireBranch()));
    }

    @PostMapping("/staff")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_STAFF_MANAGE')")
    public ResponseEntity<StaffProfileResponse> createStaff(@Valid @RequestBody CreateStaffProfileRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(staffAndGpsService.createStaffProfile(requireOrg(), requireBranch(), req));
    }

    @PatchMapping("/staff/{staffProfileId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_STAFF_MANAGE')")
    public ResponseEntity<StaffProfileResponse> updateStaffStatus(
            @PathVariable UUID staffProfileId, @Valid @RequestBody UpdateStaffStatusRequest req) {
        return ResponseEntity.ok(staffAndGpsService.updateStaffStatus(requireOrg(), requireBranch(), staffProfileId, req));
    }

    @GetMapping("/staff/{staffProfileId}/credentials")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_STAFF_DOC_VIEW')")
    public ResponseEntity<List<StaffCredentialResponse>> listCredentials(@PathVariable UUID staffProfileId) {
        return ResponseEntity.ok(staffAndGpsService.listCredentials(requireOrg(), requireBranch(), staffProfileId));
    }

    @PostMapping("/staff/{staffProfileId}/credentials")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_STAFF_DOC_MANAGE')")
    public ResponseEntity<StaffCredentialResponse> createCredential(
            @PathVariable UUID staffProfileId, @Valid @RequestBody CreateStaffCredentialRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(staffAndGpsService.createCredential(requireOrg(), requireBranch(), staffProfileId, req));
    }

    @PatchMapping("/staff/{staffProfileId}/credentials/{credentialId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_STAFF_DOC_MANAGE')")
    public ResponseEntity<StaffCredentialResponse> updateCredentialStatus(
            @PathVariable UUID staffProfileId, @PathVariable UUID credentialId,
            @Valid @RequestBody UpdateCredentialStatusRequest req) {
        return ResponseEntity.ok(staffAndGpsService.updateCredentialStatus(
                requireOrg(), requireBranch(), staffProfileId, credentialId, req));
    }

    @PostMapping(value = "/staff/{staffProfileId}/credentials/{credentialId}/document", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_STAFF_DOC_MANAGE')")
    public ResponseEntity<StaffCredentialResponse> uploadCredentialDoc(
            @PathVariable UUID staffProfileId, @PathVariable UUID credentialId,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(staffAndGpsService.uploadCredentialDocument(
                requireOrg(), requireBranch(), staffProfileId, credentialId, file));
    }

    @GetMapping("/staff/{staffProfileId}/credentials/{credentialId}/document")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_STAFF_DOC_VIEW')")
    public ResponseEntity<byte[]> downloadCredentialDoc(
            @PathVariable UUID staffProfileId, @PathVariable UUID credentialId) {
        RestrictedAttachmentService.RestrictedContent c = staffAndGpsService.downloadCredentialDocument(
                requireOrg(), requireBranch(), staffProfileId, credentialId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store, private")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(c.fileName()).build().toString())
                .contentType(MediaType.parseMediaType(c.contentType()))
                .body(c.bytes());
    }

    @GetMapping("/staff/{staffProfileId}/access-logs")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_STAFF_DOC_VIEW')")
    public ResponseEntity<List<com.empuci.school_mgt_system.modules.transport.entity.TransportStaffAccessLog>> listStaffAccessLogs(
            @PathVariable UUID staffProfileId) {
        return ResponseEntity.ok(staffAndGpsService.listStaffAccessLogs(requireOrg(), requireBranch(), staffProfileId));
    }

    @GetMapping("/staff-assignments")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_STAFF_VIEW')")
    public ResponseEntity<List<StaffAssignmentResponse>> listStaffAssignments() {
        return ResponseEntity.ok(staffAndGpsService.listStaffAssignments(requireOrg(), requireBranch()));
    }

    @PostMapping("/staff-assignments")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ASSIGNMENT_MANAGE')")
    public ResponseEntity<StaffAssignmentResponse> createStaffAssignment(
            @Valid @RequestBody CreateStaffAssignmentRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(staffAndGpsService.createStaffAssignment(requireOrg(), requireBranch(), req));
    }

    @PatchMapping("/staff-assignments/{assignmentId}/end")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_ASSIGNMENT_MANAGE')")
    public ResponseEntity<StaffAssignmentResponse> endStaffAssignment(
            @PathVariable UUID assignmentId, @RequestBody(required = false) EndAssignmentRequest req) {
        return ResponseEntity.ok(staffAndGpsService.endStaffAssignment(
                requireOrg(), requireBranch(), assignmentId, req != null ? req : new EndAssignmentRequest(null, null)));
    }

    // ---------------- Provider-Independent GPS Metadata ----------------

    @GetMapping("/gps-devices")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_VIEW')")
    public ResponseEntity<List<GpsDeviceResponse>> listGpsDevices() {
        return ResponseEntity.ok(staffAndGpsService.listGpsDevices(requireOrg(), requireBranch()));
    }

    @PostMapping("/gps-devices")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_GPS_CONFIG_MANAGE')")
    public ResponseEntity<GpsDeviceResponse> registerGpsDevice(@Valid @RequestBody RegisterGpsDeviceRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(staffAndGpsService.registerGpsDevice(requireOrg(), requireBranch(), req));
    }

    @PatchMapping("/gps-devices/{deviceId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_GPS_CONFIG_MANAGE')")
    public ResponseEntity<GpsDeviceResponse> updateGpsDeviceStatus(
            @PathVariable UUID deviceId, @Valid @RequestBody UpdateGpsDeviceStatusRequest req) {
        return ResponseEntity.ok(staffAndGpsService.updateGpsDeviceStatus(requireOrg(), requireBranch(), deviceId, req));
    }

    @GetMapping("/gps-bindings")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_VEHICLE_VIEW')")
    public ResponseEntity<List<VehicleGpsAssignmentResponse>> listGpsBindings(
            @RequestParam(required = false) UUID vehicleId) {
        return ResponseEntity.ok(staffAndGpsService.listVehicleGpsBindings(requireOrg(), requireBranch(), vehicleId));
    }

    @PostMapping("/gps-bindings")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_GPS_CONFIG_MANAGE')")
    public ResponseEntity<VehicleGpsAssignmentResponse> bindGpsDevice(@Valid @RequestBody BindGpsDeviceRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(staffAndGpsService.bindGpsDeviceToVehicle(requireOrg(), requireBranch(), req));
    }

    @PatchMapping("/gps-bindings/{bindingId}/end")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'TRANSPORT_GPS_CONFIG_MANAGE')")
    public ResponseEntity<VehicleGpsAssignmentResponse> unbindGpsDevice(
            @PathVariable UUID bindingId, @RequestBody(required = false) EndAssignmentRequest req) {
        return ResponseEntity.ok(staffAndGpsService.unbindGpsDevice(
                requireOrg(), requireBranch(), bindingId, req != null ? req : new EndAssignmentRequest(null, null)));
    }

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Organisation context is required");
        }
        return orgId;
    }

    private UUID requireBranch() {
        UUID branchId = BranchContext.getBranchId();
        if (branchId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Active branch context is required");
        }
        return branchId;
    }
}
