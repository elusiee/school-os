package com.empuci.school_mgt_system.modules.transport.service;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.media.enums.RestrictedAttachmentDomain;
import com.empuci.school_mgt_system.modules.media.service.RestrictedAttachmentService;
import com.empuci.school_mgt_system.modules.transport.dto.TransportFoundationDtos.*;
import com.empuci.school_mgt_system.modules.transport.entity.*;
import com.empuci.school_mgt_system.modules.transport.repository.*;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Phase E (T1-A & T1-B) — Transport providers, contracts, fleet vehicles,
 * effective-dated vehicle assignments, documents, inspections, and maintenance.
 *
 * <p>No pricing/billing fields (D9 unresolved) and no route/trip/telemetry logic.</p>
 */
@Service
@RequiredArgsConstructor
public class TransportProviderAndFleetService {

    private final OperationalAccessEvaluator accessEvaluator;
    private final TransportProviderRepository providerRepository;
    private final TransportProviderBranchRepository providerBranchRepository;
    private final TransportProviderContractRepository contractRepository;
    private final TransportProviderHistoryRepository providerHistoryRepository;
    private final TransportVehicleRepository vehicleRepository;
    private final TransportVehicleAssignmentRepository vehicleAssignmentRepository;
    private final TransportVehicleDocumentRepository vehicleDocumentRepository;
    private final TransportVehicleInspectionRepository inspectionRepository;
    private final TransportVehicleMaintenanceRecordRepository maintenanceRepository;
    private final TransportVehicleHistoryRepository vehicleHistoryRepository;
    private final TransportStaffProfileRepository staffProfileRepository;
    private final TransportStaffAssignmentRepository staffAssignmentRepository;
    private final TransportGpsDeviceRepository gpsDeviceRepository;
    private final RestrictedAttachmentService restrictedAttachmentService;
    private final AuditService auditService;

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public TransportFoundationSummary summary(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_VEHICLE_VIEW");
        List<TransportProvider> providers = providerRepository.findByOrganizationIdOrderByNameAsc(orgId);
        List<TransportVehicle> vehicles = vehicleRepository
                .findByOrganizationIdAndHomeBranchIdOrderByRegistrationNumberAsc(orgId, branchId);
        long activeContracts = providers.stream()
                .flatMap(p -> contractRepository.findByOrganizationIdAndProviderIdOrderByEffectiveFromDesc(orgId, p.getId()).stream())
                .filter(c -> c.getStatus() == TransportProviderContract.Status.ACTIVE)
                .filter(c -> c.getBranchId() == null || branchId.equals(c.getBranchId()))
                .count();
        long activeVehicles = vehicles.stream().filter(v -> v.getStatus() == TransportVehicle.Status.ACTIVE).count();
        long unavailableVehicles = vehicles.stream()
                .filter(v -> v.getStatus() == TransportVehicle.Status.MAINTENANCE
                        || v.getStatus() == TransportVehicle.Status.OUT_OF_SERVICE)
                .count();
        long activeStaff = staffProfileRepository.findByOrganizationIdAndHomeBranchIdOrderByCreatedAtDesc(orgId, branchId)
                .stream().filter(s -> s.getStatus() == TransportStaffProfile.Status.ACTIVE).count();
        long activeAssignments = staffAssignmentRepository.findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(orgId, branchId)
                .stream().filter(a -> a.getStatus() == TransportStaffAssignment.Status.ACTIVE).count();
        long gpsDevices = gpsDeviceRepository.findByOrganizationIdOrderByLabelAsc(orgId).stream()
                .filter(d -> d.getBranchId() == null || branchId.equals(d.getBranchId()))
                .count();
        return new TransportFoundationSummary(
                branchId, providers.size(), activeContracts, vehicles.size(),
                activeVehicles, unavailableVehicles, activeStaff, activeAssignments, gpsDevices
        );
    }

    // ---------------- Providers & Branch Links ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<ProviderResponse> listProviders(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_PROVIDER_VIEW");
        return providerRepository.findByOrganizationIdOrderByNameAsc(orgId).stream()
                .map(this::toProviderResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public ProviderResponse createProvider(UUID orgId, UUID branchId, CreateProviderRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_PROVIDER_MANAGE", null, null, false);
        String code = req.code().trim().toUpperCase();
        if (providerRepository.existsByOrganizationIdAndCodeIgnoreCase(orgId, code)) {
            throw conflict("Transport provider code already exists: " + code);
        }
        TransportProvider saved = providerRepository.saveAndFlush(TransportProvider.builder()
                .organizationId(orgId).code(code).name(req.name().trim())
                .ownershipMode(req.ownershipMode()).status(TransportProvider.Status.ACTIVE)
                .contactName(trimOrNull(req.contactName()))
                .contactEmail(trimOrNull(req.contactEmail()))
                .contactPhone(trimOrNull(req.contactPhone()))
                .address(trimOrNull(req.address()))
                .registrationRef(trimOrNull(req.registrationRef()))
                .notes(trimOrNull(req.notes()))
                .createdBy(actor.userId()).updatedBy(actor.userId())
                .build());
        recordProviderHistory(orgId, branchId, saved.getId(), null, "CREATED", null,
                saved.getStatus().name(), "Provider created (" + saved.getOwnershipMode() + ")", actor.userId());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "TRANSPORT_PROVIDER_CREATED", "TRANSPORT_PROVIDER", saved.getId(),
                "code=" + saved.getCode() + ",mode=" + saved.getOwnershipMode());
        return toProviderResponse(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public ProviderResponse updateProviderStatus(UUID orgId, UUID branchId, UUID providerId, UpdateProviderStatusRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_PROVIDER_MANAGE",
                ResourceType.TRANSPORT_PROVIDER, providerId, false);
        TransportProvider provider = requireProvider(orgId, providerId);
        String prev = provider.getStatus().name();
        provider.setStatus(req.status());
        provider.setUpdatedBy(actor.userId());
        TransportProvider saved = providerRepository.saveAndFlush(provider);
        recordProviderHistory(orgId, branchId, saved.getId(), null, "STATUS_CHANGED", prev,
                saved.getStatus().name(), req.reason() != null && !req.reason().isBlank() ? req.reason().trim() : "Status updated",
                actor.userId());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "TRANSPORT_PROVIDER_STATUS_UPDATED", "TRANSPORT_PROVIDER", saved.getId(),
                "from=" + prev + ",to=" + saved.getStatus());
        return toProviderResponse(saved);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<ProviderBranchResponse> listProviderBranches(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_PROVIDER_VIEW");
        return providerBranchRepository.findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(orgId, branchId)
                .stream().map(this::toProviderBranchResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public ProviderBranchResponse linkProviderToBranch(UUID orgId, UUID branchId, LinkProviderBranchRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_PROVIDER_MANAGE",
                ResourceType.TRANSPORT_PROVIDER, req.providerId(), false);
        TransportProvider provider = requireProvider(orgId, req.providerId());
        if (provider.getStatus() == TransportProvider.Status.ENDED) {
            throw conflict("Cannot link an ended provider to a branch");
        }
        assertValidDates(req.effectiveFrom(), req.effectiveTo());
        try {
            TransportProviderBranch saved = providerBranchRepository.saveAndFlush(TransportProviderBranch.builder()
                    .organizationId(orgId).branchId(branchId).providerId(provider.getId())
                    .status(TransportProviderBranch.Status.ACTIVE)
                    .effectiveFrom(req.effectiveFrom()).effectiveTo(req.effectiveTo())
                    .notes(trimOrNull(req.notes())).createdBy(actor.userId()).build());
            recordProviderHistory(orgId, branchId, provider.getId(), null, "BRANCH_LINKED", null,
                    "ACTIVE", "Linked to branch from " + req.effectiveFrom(), actor.userId());
            return toProviderBranchResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("Provider already has an overlapping active link to this branch");
        }
    }

    // ---------------- Contracts ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<ContractResponse> listContracts(UUID orgId, UUID branchId, UUID providerId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_PROVIDER_VIEW");
        requireProvider(orgId, providerId);
        return contractRepository.findByOrganizationIdAndProviderIdOrderByEffectiveFromDesc(orgId, providerId)
                .stream()
                .filter(c -> c.getBranchId() == null || branchId.equals(c.getBranchId()))
                .map(this::toContractResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public ContractResponse createContract(UUID orgId, UUID branchId, CreateContractRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_PROVIDER_MANAGE",
                ResourceType.TRANSPORT_PROVIDER, req.providerId(), false);
        TransportProvider provider = requireProvider(orgId, req.providerId());
        assertValidDates(req.effectiveFrom(), req.effectiveTo());
        UUID scopeBranch = req.branchId() != null ? req.branchId() : branchId;
        if (!branchId.equals(scopeBranch)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cannot create contract for another branch");
        }
        try {
            TransportProviderContract saved = contractRepository.saveAndFlush(TransportProviderContract.builder()
                    .organizationId(orgId).branchId(scopeBranch).providerId(provider.getId())
                    .contractReference(req.contractReference().trim().toUpperCase())
                    .title(req.title().trim())
                    .status(TransportProviderContract.Status.DRAFT)
                    .effectiveFrom(req.effectiveFrom()).effectiveTo(req.effectiveTo())
                    .renewalDate(req.renewalDate()).renewalNoticeDays(req.renewalNoticeDays())
                    .serviceScopeNotes(trimOrNull(req.serviceScopeNotes()))
                    .createdBy(actor.userId()).updatedBy(actor.userId()).build());
            recordProviderHistory(orgId, scopeBranch, provider.getId(), saved.getId(), "CONTRACT_CREATED", null,
                    "DRAFT", "Contract created: " + saved.getContractReference(), actor.userId());
            auditService.recordForOrganization(orgId, scopeBranch, actor.userId(),
                    "TRANSPORT_CONTRACT_CREATED", "TRANSPORT_PROVIDER_CONTRACT", saved.getId(),
                    "providerId=" + provider.getId() + ",ref=" + saved.getContractReference());
            return toContractResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("Contract reference already exists for this provider");
        }
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public ContractResponse updateContractStatus(UUID orgId, UUID branchId, UUID contractId, UpdateContractStatusRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_PROVIDER_MANAGE", null, null, false);
        TransportProviderContract c = contractRepository.findByIdAndOrganizationId(contractId, orgId)
                .orElseThrow(() -> notFound("Transport contract not found"));
        if (c.getBranchId() != null && !branchId.equals(c.getBranchId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Contract belongs to another branch");
        }
        String prev = c.getStatus().name();
        c.setStatus(req.status());
        c.setUpdatedBy(actor.userId());
        TransportProviderContract saved = contractRepository.saveAndFlush(c);
        recordProviderHistory(orgId, branchId, saved.getProviderId(), saved.getId(), "CONTRACT_STATUS_CHANGED",
                prev, saved.getStatus().name(),
                req.reason() != null && !req.reason().isBlank() ? req.reason().trim() : "Contract status updated",
                actor.userId());
        return toContractResponse(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public ContractResponse uploadContractDocument(UUID orgId, UUID branchId, UUID contractId, MultipartFile file) {
        TransportProviderContract c = contractRepository.findByIdAndOrganizationId(contractId, orgId)
                .orElseThrow(() -> notFound("Transport contract not found"));
        if (c.getBranchId() != null && !branchId.equals(c.getBranchId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Contract belongs to another branch");
        }
        accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_PROVIDER_MANAGE",
                ResourceType.TRANSPORT_PROVIDER, c.getProviderId(), false);
        var meta = restrictedAttachmentService.upload(
                file, RestrictedAttachmentDomain.TRANSPORT_PROVIDER_DOC,
                "TRANSPORT_PROVIDER_CONTRACT", contractId, branchId, null);
        c.setDocumentAttachmentId(meta.id());
        return toContractResponse(contractRepository.saveAndFlush(c));
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<HistoryEntryResponse> listProviderHistory(UUID orgId, UUID branchId, UUID providerId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_PROVIDER_VIEW");
        requireProvider(orgId, providerId);
        return providerHistoryRepository.findByOrganizationIdAndProviderIdOrderByRecordedAtDesc(orgId, providerId)
                .stream().map(h -> new HistoryEntryResponse(h.getId(), h.getEventType(), h.getFromStatus(),
                        h.getToStatus(), h.getSummary(), h.getActorUserId(), h.getRecordedAt())).toList();
    }

    // ---------------- Fleet & Vehicles ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<VehicleResponse> listVehicles(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_VEHICLE_VIEW");
        return vehicleRepository.findByOrganizationIdAndHomeBranchIdOrderByRegistrationNumberAsc(orgId, branchId)
                .stream().map(this::toVehicleResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public VehicleResponse createVehicle(UUID orgId, UUID branchId, CreateVehicleRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_VEHICLE_MANAGE", null, null, false);
        if (req.ownershipType() == TransportVehicle.OwnershipType.PROVIDER_OWNED) {
            if (req.providerId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Contracted provider is required for provider-owned vehicles");
            }
            TransportProvider provider = requireProvider(orgId, req.providerId());
            if (provider.getOwnershipMode() != TransportProvider.OwnershipMode.CONTRACTED) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Provider-owned vehicles must reference a CONTRACTED provider");
            }
        } else if (req.providerId() != null) {
            requireProvider(orgId, req.providerId());
        }
        String reg = req.registrationNumber().trim().toUpperCase();
        if (vehicleRepository.existsByOrganizationIdAndRegistrationNumberIgnoreCase(orgId, reg)) {
            throw conflict("Vehicle registration number already exists: " + reg);
        }
        TransportVehicle saved = vehicleRepository.saveAndFlush(TransportVehicle.builder()
                .organizationId(orgId).homeBranchId(branchId)
                .ownershipType(req.ownershipType()).providerId(req.providerId())
                .registrationNumber(reg).fleetCode(trimOrNull(req.fleetCode()))
                .vinOrChassis(trimOrNull(req.vinOrChassis()))
                .make(trimOrNull(req.make())).model(trimOrNull(req.model()))
                .modelYear(req.modelYear()).vehicleType(req.vehicleType())
                .seatingCapacity(req.seatingCapacity())
                .accessible(Boolean.TRUE.equals(req.accessible()))
                .fuelType(req.fuelType()).status(TransportVehicle.Status.ACTIVE)
                .notes(trimOrNull(req.notes()))
                .createdBy(actor.userId()).updatedBy(actor.userId()).build());
        recordVehicleHistory(orgId, branchId, saved.getId(), "CREATED", null, saved.getStatus().name(),
                "Vehicle registered (" + saved.getOwnershipType() + ")", actor.userId());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "TRANSPORT_VEHICLE_CREATED", "TRANSPORT_VEHICLE", saved.getId(),
                "reg=" + saved.getRegistrationNumber() + ",ownership=" + saved.getOwnershipType());
        return toVehicleResponse(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public VehicleResponse updateVehicleStatus(UUID orgId, UUID branchId, UUID vehicleId, UpdateVehicleStatusRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_VEHICLE_MANAGE",
                ResourceType.TRANSPORT_VEHICLE, vehicleId, false);
        TransportVehicle v = requireVehicle(orgId, branchId, vehicleId);
        if (req.status() == TransportVehicle.Status.ACTIVE) {
            long openBlocking = maintenanceRepository
                    .countByOrganizationIdAndVehicleIdAndBlocksOperationTrueAndClearedForUseFalseAndStatusNotIn(
                            orgId, vehicleId, List.of(TransportVehicleMaintenanceRecord.Status.CANCELLED));
            if (openBlocking > 0) {
                throw conflict("Vehicle has unresolved blocking maintenance and cannot be marked ACTIVE");
            }
        }
        String prev = v.getStatus().name();
        v.setStatus(req.status());
        v.setUpdatedBy(actor.userId());
        TransportVehicle saved = vehicleRepository.saveAndFlush(v);
        recordVehicleHistory(orgId, branchId, saved.getId(), "STATUS_CHANGED", prev, saved.getStatus().name(),
                req.reason() != null && !req.reason().isBlank() ? req.reason().trim() : "Status updated",
                actor.userId());
        return toVehicleResponse(saved);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<VehicleAssignmentResponse> listVehicleAssignments(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_VEHICLE_VIEW");
        return vehicleAssignmentRepository.findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(orgId, branchId)
                .stream().map(this::toVehicleAssignmentResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public VehicleAssignmentResponse createVehicleAssignment(UUID orgId, UUID branchId, CreateVehicleAssignmentRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ASSIGNMENT_MANAGE",
                ResourceType.TRANSPORT_VEHICLE, req.vehicleId(), false);
        TransportVehicle vehicle = vehicleRepository.findByIdAndOrganizationId(req.vehicleId(), orgId)
                .orElseThrow(() -> notFound("Vehicle not found"));
        if (vehicle.getStatus() == TransportVehicle.Status.RETIRED
                || vehicle.getStatus() == TransportVehicle.Status.OUT_OF_SERVICE) {
            throw conflict("Cannot assign a retired or out-of-service vehicle");
        }
        if (req.providerId() != null) {
            requireProvider(orgId, req.providerId());
        }
        if (vehicle.getOwnershipType() == TransportVehicle.OwnershipType.PROVIDER_OWNED
                && req.providerId() != null && !req.providerId().equals(vehicle.getProviderId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Provider-owned vehicle cannot be assigned under a different provider");
        }
        assertValidDates(req.effectiveFrom(), req.effectiveTo());
        try {
            TransportVehicleAssignment saved = vehicleAssignmentRepository.saveAndFlush(
                    TransportVehicleAssignment.builder()
                            .organizationId(orgId).branchId(branchId)
                            .providerId(req.providerId() != null ? req.providerId() : vehicle.getProviderId())
                            .vehicleId(vehicle.getId())
                            .status(TransportVehicleAssignment.Status.ACTIVE)
                            .effectiveFrom(req.effectiveFrom()).effectiveTo(req.effectiveTo())
                            .reason(trimOrNull(req.reason())).assignedBy(actor.userId()).build());
            recordVehicleHistory(orgId, branchId, vehicle.getId(), "ASSIGNED_TO_BRANCH", null, "ACTIVE",
                    "Assigned to branch from " + req.effectiveFrom(), actor.userId());
            return toVehicleAssignmentResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("Vehicle already has an overlapping active assignment");
        }
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public VehicleAssignmentResponse endVehicleAssignment(UUID orgId, UUID branchId, UUID assignmentId, EndAssignmentRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ASSIGNMENT_MANAGE", null, null, false);
        TransportVehicleAssignment a = vehicleAssignmentRepository.findByIdAndOrganizationId(assignmentId, orgId)
                .orElseThrow(() -> notFound("Vehicle assignment not found"));
        if (!branchId.equals(a.getBranchId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Assignment belongs to another branch");
        }
        LocalDate end = req.effectiveTo() != null ? req.effectiveTo() : LocalDate.now();
        assertValidDates(a.getEffectiveFrom(), end);
        String prev = a.getStatus().name();
        a.setEffectiveTo(end);
        a.setStatus(TransportVehicleAssignment.Status.ENDED);
        TransportVehicleAssignment saved = vehicleAssignmentRepository.saveAndFlush(a);
        recordVehicleHistory(orgId, branchId, saved.getVehicleId(), "ASSIGNMENT_ENDED", prev, "ENDED",
                req.reason() != null && !req.reason().isBlank() ? req.reason().trim() : "Assignment ended", actor.userId());
        return toVehicleAssignmentResponse(saved);
    }

    // ---------------- Vehicle Documents, Inspections & Maintenance ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<VehicleDocumentResponse> listVehicleDocuments(UUID orgId, UUID branchId, UUID vehicleId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_VEHICLE_VIEW");
        requireVehicle(orgId, branchId, vehicleId);
        return vehicleDocumentRepository.findByOrganizationIdAndVehicleIdOrderByExpiryDateAsc(orgId, vehicleId)
                .stream().map(this::toVehicleDocumentResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public VehicleDocumentResponse createVehicleDocument(UUID orgId, UUID branchId, CreateVehicleDocumentRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_VEHICLE_MANAGE",
                ResourceType.TRANSPORT_VEHICLE, req.vehicleId(), false);
        requireVehicle(orgId, branchId, req.vehicleId());
        assertValidDates(req.issuedDate(), req.expiryDate());
        TransportVehicleDocument saved = vehicleDocumentRepository.saveAndFlush(TransportVehicleDocument.builder()
                .organizationId(orgId).branchId(branchId).vehicleId(req.vehicleId())
                .docType(req.docType()).documentNumber(trimOrNull(req.documentNumber()))
                .issuingAuthority(trimOrNull(req.issuingAuthority()))
                .issuedDate(req.issuedDate()).expiryDate(req.expiryDate())
                .verificationStatus(req.verificationStatus() != null
                        ? req.verificationStatus() : TransportVehicleDocument.VerificationStatus.PENDING)
                .notes(trimOrNull(req.notes())).createdBy(actor.userId()).build());
        return toVehicleDocumentResponse(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public VehicleDocumentResponse uploadVehicleDocumentAttachment(UUID orgId, UUID branchId, UUID docId, MultipartFile file) {
        TransportVehicleDocument doc = vehicleDocumentRepository.findByIdAndOrganizationIdAndBranchId(docId, orgId, branchId)
                .orElseThrow(() -> notFound("Vehicle document not found"));
        accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_VEHICLE_MANAGE",
                ResourceType.TRANSPORT_VEHICLE, doc.getVehicleId(), false);
        var meta = restrictedAttachmentService.upload(
                file, RestrictedAttachmentDomain.TRANSPORT_VEHICLE_DOC,
                "TRANSPORT_VEHICLE_DOCUMENT", docId, branchId, null);
        doc.setAttachmentId(meta.id());
        return toVehicleDocumentResponse(vehicleDocumentRepository.saveAndFlush(doc));
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RestrictedAttachmentService.RestrictedContent downloadVehicleDocumentAttachment(
            UUID orgId, UUID branchId, UUID docId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_VEHICLE_VIEW");
        TransportVehicleDocument doc = vehicleDocumentRepository.findByIdAndOrganizationIdAndBranchId(docId, orgId, branchId)
                .orElseThrow(() -> notFound("Vehicle document not found"));
        if (doc.getAttachmentId() == null) {
            throw notFound("No file attached to this vehicle document");
        }
        return restrictedAttachmentService.download(
                doc.getAttachmentId(), RestrictedAttachmentDomain.TRANSPORT_VEHICLE_DOC, branchId);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<InspectionResponse> listInspections(UUID orgId, UUID branchId, UUID vehicleId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_VEHICLE_VIEW");
        List<TransportVehicleInspection> rows = vehicleId != null
                ? inspectionRepository.findByOrganizationIdAndVehicleIdOrderByInspectedAtDesc(orgId, vehicleId)
                : inspectionRepository.findByOrganizationIdAndBranchIdOrderByInspectedAtDesc(orgId, branchId);
        return rows.stream().filter(i -> branchId.equals(i.getBranchId())).map(this::toInspectionResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public InspectionResponse recordInspection(UUID orgId, UUID branchId, RecordInspectionRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_VEHICLE_INSPECT",
                ResourceType.TRANSPORT_VEHICLE, req.vehicleId(), false);
        TransportVehicle v = requireVehicle(orgId, branchId, req.vehicleId());
        boolean blocks = Boolean.TRUE.equals(req.blocksOperation())
                || req.result() == TransportVehicleInspection.Result.FAIL;
        TransportVehicleInspection saved = inspectionRepository.saveAndFlush(TransportVehicleInspection.builder()
                .organizationId(orgId).branchId(branchId).vehicleId(v.getId())
                .inspectionType(req.inspectionType()).result(req.result())
                .inspectorUserId(actor.userId()).odometerKm(req.odometerKm())
                .nextDueDate(req.nextDueDate()).blocksOperation(blocks)
                .findings(trimOrNull(req.findings())).build());
        if (blocks && v.getStatus() == TransportVehicle.Status.ACTIVE) {
            v.setStatus(TransportVehicle.Status.OUT_OF_SERVICE);
            v.setUpdatedBy(actor.userId());
            vehicleRepository.saveAndFlush(v);
            recordVehicleHistory(orgId, branchId, v.getId(), "INSPECTION_BLOCKED", "ACTIVE", "OUT_OF_SERVICE",
                    "Failed inspection (" + req.inspectionType() + ")", actor.userId());
        }
        return toInspectionResponse(saved);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<MaintenanceResponse> listMaintenance(UUID orgId, UUID branchId, UUID vehicleId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_VEHICLE_VIEW");
        List<TransportVehicleMaintenanceRecord> rows = vehicleId != null
                ? maintenanceRepository.findByOrganizationIdAndVehicleIdOrderByCreatedAtDesc(orgId, vehicleId)
                : maintenanceRepository.findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId);
        return rows.stream().filter(m -> branchId.equals(m.getBranchId())).map(this::toMaintenanceResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public MaintenanceResponse createMaintenance(UUID orgId, UUID branchId, CreateMaintenanceRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_MAINTENANCE_MANAGE",
                ResourceType.TRANSPORT_VEHICLE, req.vehicleId(), false);
        TransportVehicle v = requireVehicle(orgId, branchId, req.vehicleId());
        boolean blocks = Boolean.TRUE.equals(req.blocksOperation());
        TransportVehicleMaintenanceRecord saved = maintenanceRepository.saveAndFlush(
                TransportVehicleMaintenanceRecord.builder()
                        .organizationId(orgId).branchId(branchId).vehicleId(v.getId())
                        .maintenanceType(req.maintenanceType())
                        .severity(req.severity() != null ? req.severity() : TransportVehicleMaintenanceRecord.Severity.MEDIUM)
                        .status(TransportVehicleMaintenanceRecord.Status.REPORTED)
                        .blocksOperation(blocks).clearedForUse(false)
                        .summary(req.summary().trim()).details(trimOrNull(req.details()))
                        .scheduledDate(req.scheduledDate()).reportedBy(actor.userId()).build());
        if (blocks && v.getStatus() == TransportVehicle.Status.ACTIVE) {
            v.setStatus(TransportVehicle.Status.MAINTENANCE);
            v.setUpdatedBy(actor.userId());
            vehicleRepository.saveAndFlush(v);
            recordVehicleHistory(orgId, branchId, v.getId(), "MAINTENANCE_BLOCKED", "ACTIVE", "MAINTENANCE",
                    "Maintenance opened: " + saved.getSummary(), actor.userId());
        }
        return toMaintenanceResponse(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public MaintenanceResponse updateMaintenance(UUID orgId, UUID branchId, UUID maintenanceId, UpdateMaintenanceRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_MAINTENANCE_MANAGE", null, null, false);
        TransportVehicleMaintenanceRecord m = maintenanceRepository
                .findByIdAndOrganizationIdAndBranchId(maintenanceId, orgId, branchId)
                .orElseThrow(() -> notFound("Vehicle maintenance record not found"));
        if (Boolean.TRUE.equals(req.clearForUse()) && req.status() != TransportVehicleMaintenanceRecord.Status.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Maintenance can only be cleared for use when status is COMPLETED");
        }
        m.setStatus(req.status());
        if (req.resolutionNotes() != null) m.setResolutionNotes(trimOrNull(req.resolutionNotes()));
        if (req.status() == TransportVehicleMaintenanceRecord.Status.COMPLETED) {
            m.setCompletedAt(Instant.now());
            if (Boolean.TRUE.equals(req.clearForUse())) {
                m.setClearedForUse(true);
                m.setClearedBy(actor.userId());
                m.setClearedAt(Instant.now());
            }
        }
        TransportVehicleMaintenanceRecord saved = maintenanceRepository.saveAndFlush(m);
        if (Boolean.TRUE.equals(saved.getClearedForUse())) {
            long remaining = maintenanceRepository
                    .countByOrganizationIdAndVehicleIdAndBlocksOperationTrueAndClearedForUseFalseAndStatusNotIn(
                            orgId, saved.getVehicleId(), List.of(TransportVehicleMaintenanceRecord.Status.CANCELLED));
            if (remaining == 0) {
                TransportVehicle v = requireVehicle(orgId, branchId, saved.getVehicleId());
                if (v.getStatus() == TransportVehicle.Status.MAINTENANCE) {
                    v.setStatus(TransportVehicle.Status.ACTIVE);
                    v.setUpdatedBy(actor.userId());
                    vehicleRepository.saveAndFlush(v);
                    recordVehicleHistory(orgId, branchId, v.getId(), "MAINTENANCE_CLEARED", "MAINTENANCE", "ACTIVE",
                            "Cleared for use after completed maintenance", actor.userId());
                }
            }
        }
        return toMaintenanceResponse(saved);
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<HistoryEntryResponse> listVehicleHistory(UUID orgId, UUID branchId, UUID vehicleId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_VEHICLE_VIEW");
        requireVehicle(orgId, branchId, vehicleId);
        return vehicleHistoryRepository.findByOrganizationIdAndVehicleIdOrderByRecordedAtDesc(orgId, vehicleId)
                .stream().map(h -> new HistoryEntryResponse(h.getId(), h.getEventType(), h.getFromStatus(),
                        h.getToStatus(), h.getSummary(), h.getActorUserId(), h.getRecordedAt())).toList();
    }

    // ---------------- Helpers ----------------

    private TransportProvider requireProvider(UUID orgId, UUID providerId) {
        return providerRepository.findByIdAndOrganizationId(providerId, orgId)
                .orElseThrow(() -> notFound("Transport provider not found"));
    }

    private TransportVehicle requireVehicle(UUID orgId, UUID branchId, UUID vehicleId) {
        return vehicleRepository.findByIdAndOrganizationIdAndHomeBranchId(vehicleId, orgId, branchId)
                .orElseThrow(() -> notFound("Vehicle not found in this branch"));
    }

    private void recordProviderHistory(UUID orgId, UUID branchId, UUID providerId, UUID contractId,
                                       String eventType, String fromStatus, String toStatus, String summary, UUID actorId) {
        providerHistoryRepository.saveAndFlush(TransportProviderHistory.builder()
                .organizationId(orgId).branchId(branchId).providerId(providerId).contractId(contractId)
                .eventType(eventType).fromStatus(fromStatus).toStatus(toStatus)
                .summary(summary).actorUserId(actorId).build());
    }

    private void recordVehicleHistory(UUID orgId, UUID branchId, UUID vehicleId,
                                      String eventType, String fromStatus, String toStatus, String summary, UUID actorId) {
        vehicleHistoryRepository.saveAndFlush(TransportVehicleHistory.builder()
                .organizationId(orgId).branchId(branchId).vehicleId(vehicleId)
                .eventType(eventType).fromStatus(fromStatus).toStatus(toStatus)
                .summary(summary).actorUserId(actorId).build());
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

    private ProviderResponse toProviderResponse(TransportProvider p) {
        return new ProviderResponse(p.getId(), p.getCode(), p.getName(), p.getOwnershipMode(), p.getStatus(),
                p.getContactName(), p.getContactEmail(), p.getContactPhone(), p.getAddress(),
                p.getRegistrationRef(), p.getNotes(), p.getCreatedAt());
    }

    private ProviderBranchResponse toProviderBranchResponse(TransportProviderBranch b) {
        return new ProviderBranchResponse(b.getId(), b.getBranchId(), b.getProviderId(), b.getStatus(),
                b.getEffectiveFrom(), b.getEffectiveTo(), b.getNotes());
    }

    private ContractResponse toContractResponse(TransportProviderContract c) {
        return new ContractResponse(c.getId(), c.getBranchId(), c.getProviderId(), c.getContractReference(),
                c.getTitle(), c.getStatus(), c.getEffectiveFrom(), c.getEffectiveTo(), c.getRenewalDate(),
                c.getRenewalNoticeDays(), c.getServiceScopeNotes(), c.getDocumentAttachmentId(), c.getCreatedAt());
    }

    private VehicleResponse toVehicleResponse(TransportVehicle v) {
        return new VehicleResponse(v.getId(), v.getHomeBranchId(), v.getOwnershipType(), v.getProviderId(),
                v.getRegistrationNumber(), v.getFleetCode(), v.getVinOrChassis(), v.getMake(), v.getModel(),
                v.getModelYear(), v.getVehicleType(), v.getSeatingCapacity(), Boolean.TRUE.equals(v.getAccessible()),
                v.getFuelType(), v.getStatus(), v.getNotes(), v.getCreatedAt());
    }

    private VehicleAssignmentResponse toVehicleAssignmentResponse(TransportVehicleAssignment a) {
        return new VehicleAssignmentResponse(a.getId(), a.getBranchId(), a.getProviderId(), a.getVehicleId(),
                a.getStatus(), a.getEffectiveFrom(), a.getEffectiveTo(), a.getReason());
    }

    private VehicleDocumentResponse toVehicleDocumentResponse(TransportVehicleDocument d) {
        return new VehicleDocumentResponse(d.getId(), d.getVehicleId(), d.getDocType(), d.getDocumentNumber(),
                d.getIssuingAuthority(), d.getIssuedDate(), d.getExpiryDate(), d.getVerificationStatus(),
                d.getAttachmentId(), d.getNotes());
    }

    private InspectionResponse toInspectionResponse(TransportVehicleInspection i) {
        return new InspectionResponse(i.getId(), i.getVehicleId(), i.getInspectionType(), i.getResult(),
                i.getInspectedAt(), i.getInspectorUserId(), i.getOdometerKm(), i.getNextDueDate(),
                Boolean.TRUE.equals(i.getBlocksOperation()), i.getFindings());
    }

    private MaintenanceResponse toMaintenanceResponse(TransportVehicleMaintenanceRecord m) {
        return new MaintenanceResponse(m.getId(), m.getVehicleId(), m.getMaintenanceType(), m.getSeverity(),
                m.getStatus(), Boolean.TRUE.equals(m.getBlocksOperation()), Boolean.TRUE.equals(m.getClearedForUse()),
                m.getSummary(), m.getDetails(), m.getScheduledDate(), m.getCompletedAt(), m.getClearedAt(),
                m.getResolutionNotes(), m.getCreatedAt());
    }
}
