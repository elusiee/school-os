package com.empuci.school_mgt_system.modules.transport.service;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.OperationalAccessEvaluator;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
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
import java.util.Map;
import java.util.UUID;

/**
 * Phase E (T1-C, T1-D & T1-GPS metadata) — Individual driver/attendant profiles
 * linked to School OS user accounts, restricted credentials & document access logs,
 * effective-dated assignments with mandatory-credential and overlap safeguards,
 * and provider-independent GPS device metadata bindings (no telemetry ingestion / D10).
 */
@Service
@RequiredArgsConstructor
public class TransportStaffAndGpsService {

    private final OperationalAccessEvaluator accessEvaluator;
    private final AuthorizationService authorizationService;
    private final UserRepository userRepository;
    private final TransportProviderRepository providerRepository;
    private final TransportVehicleRepository vehicleRepository;
    private final TransportStaffProfileRepository staffProfileRepository;
    private final TransportStaffCredentialRepository credentialRepository;
    private final TransportStaffAccessLogRepository staffAccessLogRepository;
    private final TransportStaffHistoryRepository staffHistoryRepository;
    private final TransportStaffAssignmentRepository staffAssignmentRepository;
    private final TransportStaffAssignmentHistoryRepository staffAssignmentHistoryRepository;
    private final TransportGpsDeviceRepository gpsDeviceRepository;
    private final TransportVehicleGpsAssignmentRepository gpsAssignmentRepository;
    private final TransportGpsAssignmentHistoryRepository gpsHistoryRepository;
    private final RestrictedAttachmentService restrictedAttachmentService;
    private final AuditService auditService;

    // ---------------- Staff Profiles (Individual Accounts Only) ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<StaffProfileResponse> listStaffProfiles(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_STAFF_VIEW");
        return staffProfileRepository.findByOrganizationIdAndHomeBranchIdOrderByCreatedAtDesc(orgId, branchId)
                .stream().map(p -> toStaffProfileResponse(orgId, p)).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public StaffProfileResponse createStaffProfile(UUID orgId, UUID branchId, CreateStaffProfileRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_STAFF_MANAGE", null, null, false);
        User linkedUser = userRepository.findByIdAndOrganizationId(req.userId(), orgId)
                .orElseThrow(() -> notFound("Linked School OS user account not found in this organisation"));
        if (!Boolean.TRUE.equals(linkedUser.getIsActive()) || Boolean.TRUE.equals(linkedUser.getIsArchived())) {
            throw conflict("Cannot create a transport staff profile for a deactivated or archived user account");
        }
        if (staffProfileRepository.existsByOrganizationIdAndUserId(orgId, req.userId())) {
            throw conflict("This user account already has a transport staff profile");
        }
        if (req.employmentType() == TransportStaffProfile.EmploymentType.CONTRACTED) {
            if (req.providerId() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Contracted provider is required for contracted staff");
            }
            TransportProvider provider = requireProvider(orgId, req.providerId());
            if (provider.getOwnershipMode() != TransportProvider.OwnershipMode.CONTRACTED
                    || provider.getStatus() != TransportProvider.Status.ACTIVE) {
                throw conflict("Contracted staff must be linked to an ACTIVE CONTRACTED provider");
            }
        } else if (req.providerId() != null) {
            requireProvider(orgId, req.providerId());
        }
        TransportStaffProfile saved = staffProfileRepository.saveAndFlush(TransportStaffProfile.builder()
                .organizationId(orgId).userId(linkedUser.getId()).homeBranchId(branchId)
                .staffRoleType(req.staffRoleType()).employmentType(req.employmentType())
                .providerId(req.providerId()).status(TransportStaffProfile.Status.ACTIVE)
                .employeeReference(trimOrNull(req.employeeReference()))
                .emergencyContactName(trimOrNull(req.emergencyContactName()))
                .emergencyContactPhone(trimOrNull(req.emergencyContactPhone()))
                .notes(trimOrNull(req.notes()))
                .createdBy(actor.userId()).updatedBy(actor.userId()).build());
        recordStaffHistory(orgId, branchId, saved.getId(), "CREATED", null, "ACTIVE",
                "Individual transport staff profile created (" + saved.getStaffRoleType() + ")", actor.userId());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "TRANSPORT_STAFF_PROFILE_CREATED", "TRANSPORT_STAFF_PROFILE", saved.getId(),
                "role=" + saved.getStaffRoleType() + ",employment=" + saved.getEmploymentType());
        return toStaffProfileResponse(orgId, saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public StaffProfileResponse updateStaffStatus(UUID orgId, UUID branchId, UUID staffProfileId, UpdateStaffStatusRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_STAFF_MANAGE", null, null, false);
        TransportStaffProfile p = requireStaffProfile(orgId, staffProfileId);
        if (!branchId.equals(p.getHomeBranchId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Staff profile belongs to another branch");
        }
        String prev = p.getStatus().name();
        p.setStatus(req.status());
        p.setUpdatedBy(actor.userId());
        TransportStaffProfile saved = staffProfileRepository.saveAndFlush(p);
        recordStaffHistory(orgId, branchId, saved.getId(), "STATUS_CHANGED", prev, saved.getStatus().name(),
                req.reason() != null && !req.reason().isBlank() ? req.reason().trim() : "Status updated", actor.userId());
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "TRANSPORT_STAFF_STATUS_UPDATED", "TRANSPORT_STAFF_PROFILE", saved.getId(),
                "from=" + prev + ",to=" + saved.getStatus());
        return toStaffProfileResponse(orgId, saved);
    }

    // ---------------- Restricted Staff Credentials & Documents ----------------
    // Explicit-grant ONLY (NO SCHOOL_OWNER bypass). Every attempt is logged append-only.

    @Transactional(transactionManager = "schoolTransactionManager")
    public List<StaffCredentialResponse> listCredentials(UUID orgId, UUID branchId, UUID staffProfileId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        if (!authorizationService.hasPermission(actor.userId(), orgId, branchId, "TRANSPORT_STAFF_DOC_VIEW")) {
            logStaffAccess(orgId, branchId, staffProfileId, actor.userId(),
                    TransportStaffAccessLog.Action.DENIED, TransportStaffAccessLog.Outcome.DENIED);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Missing explicit permission: TRANSPORT_STAFF_DOC_VIEW");
        }
        requireStaffProfile(orgId, staffProfileId);
        logStaffAccess(orgId, branchId, staffProfileId, actor.userId(),
                TransportStaffAccessLog.Action.VIEW_CREDENTIALS, TransportStaffAccessLog.Outcome.ALLOWED);
        return credentialRepository.findByOrganizationIdAndStaffProfileIdOrderByExpiryDateAsc(orgId, staffProfileId)
                .stream().map(this::toCredentialResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public StaffCredentialResponse createCredential(UUID orgId, UUID branchId, UUID staffProfileId, CreateStaffCredentialRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_STAFF_DOC_MANAGE", null, null, false);
        requireStaffProfile(orgId, staffProfileId);
        assertValidDates(req.issuedDate(), req.expiryDate());
        TransportStaffCredential saved = credentialRepository.saveAndFlush(TransportStaffCredential.builder()
                .organizationId(orgId).staffProfileId(staffProfileId)
                .credentialType(req.credentialType())
                .issuingJurisdiction(trimOrNull(req.issuingJurisdiction()))
                .credentialNumberMasked(maskIdentifier(req.credentialNumberMasked()))
                .issuedDate(req.issuedDate()).expiryDate(req.expiryDate())
                .isMandatory(req.isMandatory() == null || req.isMandatory())
                .verificationStatus(req.verificationStatus() != null
                        ? req.verificationStatus() : TransportStaffCredential.VerificationStatus.PENDING)
                .verificationNotes(trimOrNull(req.verificationNotes()))
                .createdBy(actor.userId()).build());
        logStaffAccess(orgId, branchId, staffProfileId, actor.userId(),
                TransportStaffAccessLog.Action.MANAGE_CREDENTIAL, TransportStaffAccessLog.Outcome.ALLOWED);
        // Never write credential numbers or personal notes into general audit_logs
        auditService.recordForOrganization(orgId, branchId, actor.userId(),
                "TRANSPORT_STAFF_CREDENTIAL_ADDED", "TRANSPORT_STAFF_PROFILE", staffProfileId,
                "type=" + saved.getCredentialType() + ",status=" + saved.getVerificationStatus());
        return toCredentialResponse(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public StaffCredentialResponse updateCredentialStatus(
            UUID orgId, UUID branchId, UUID staffProfileId, UUID credentialId, UpdateCredentialStatusRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_STAFF_DOC_MANAGE", null, null, false);
        TransportStaffCredential c = credentialRepository
                .findByIdAndOrganizationIdAndStaffProfileId(credentialId, orgId, staffProfileId)
                .orElseThrow(() -> notFound("Staff credential not found"));
        c.setVerificationStatus(req.verificationStatus());
        if (req.verificationNotes() != null) c.setVerificationNotes(trimOrNull(req.verificationNotes()));
        if (req.verificationStatus() == TransportStaffCredential.VerificationStatus.VERIFIED) {
            c.setVerifiedBy(actor.userId());
            c.setVerifiedAt(Instant.now());
        }
        TransportStaffCredential saved = credentialRepository.saveAndFlush(c);
        logStaffAccess(orgId, branchId, staffProfileId, actor.userId(),
                TransportStaffAccessLog.Action.MANAGE_CREDENTIAL, TransportStaffAccessLog.Outcome.ALLOWED);
        return toCredentialResponse(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public StaffCredentialResponse uploadCredentialDocument(
            UUID orgId, UUID branchId, UUID staffProfileId, UUID credentialId, MultipartFile file) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_STAFF_DOC_MANAGE", null, null, false);
        TransportStaffCredential c = credentialRepository
                .findByIdAndOrganizationIdAndStaffProfileId(credentialId, orgId, staffProfileId)
                .orElseThrow(() -> notFound("Staff credential not found"));
        var meta = restrictedAttachmentService.upload(
                file, RestrictedAttachmentDomain.TRANSPORT_STAFF_CREDENTIAL,
                "TRANSPORT_STAFF_CREDENTIAL", credentialId, branchId, null);
        c.setAttachmentId(meta.id());
        logStaffAccess(orgId, branchId, staffProfileId, actor.userId(),
                TransportStaffAccessLog.Action.UPLOAD_DOC, TransportStaffAccessLog.Outcome.ALLOWED);
        return toCredentialResponse(credentialRepository.saveAndFlush(c));
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RestrictedAttachmentService.RestrictedContent downloadCredentialDocument(
            UUID orgId, UUID branchId, UUID staffProfileId, UUID credentialId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        if (!authorizationService.hasPermission(actor.userId(), orgId, branchId, "TRANSPORT_STAFF_DOC_VIEW")) {
            logStaffAccess(orgId, branchId, staffProfileId, actor.userId(),
                    TransportStaffAccessLog.Action.DENIED, TransportStaffAccessLog.Outcome.DENIED);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Missing explicit permission: TRANSPORT_STAFF_DOC_VIEW");
        }
        TransportStaffCredential c = credentialRepository
                .findByIdAndOrganizationIdAndStaffProfileId(credentialId, orgId, staffProfileId)
                .orElseThrow(() -> notFound("Staff credential not found"));
        if (c.getAttachmentId() == null) {
            throw notFound("No document attached to this credential");
        }
        RestrictedAttachmentService.RestrictedContent content = restrictedAttachmentService.download(
                c.getAttachmentId(), RestrictedAttachmentDomain.TRANSPORT_STAFF_CREDENTIAL, branchId);
        logStaffAccess(orgId, branchId, staffProfileId, actor.userId(),
                TransportStaffAccessLog.Action.DOWNLOAD_DOC, TransportStaffAccessLog.Outcome.ALLOWED);
        return content;
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<TransportStaffAccessLog> listStaffAccessLogs(UUID orgId, UUID branchId, UUID staffProfileId) {
        AuthenticatedUser actor = accessEvaluator.requireActiveUser(orgId);
        if (!authorizationService.hasPermission(actor.userId(), orgId, branchId, "TRANSPORT_STAFF_DOC_VIEW")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Missing explicit permission: TRANSPORT_STAFF_DOC_VIEW");
        }
        requireStaffProfile(orgId, staffProfileId);
        return staffAccessLogRepository
                .findByOrganizationIdAndStaffProfileIdOrderByRecordedAtDesc(orgId, staffProfileId);
    }

    // ---------------- Effective-Dated Staff Assignments ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<StaffAssignmentResponse> listStaffAssignments(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_STAFF_VIEW");
        return staffAssignmentRepository.findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(orgId, branchId)
                .stream().map(this::toStaffAssignmentResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public StaffAssignmentResponse createStaffAssignment(UUID orgId, UUID branchId, CreateStaffAssignmentRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ASSIGNMENT_MANAGE",
                req.vehicleId() != null ? ResourceType.TRANSPORT_VEHICLE : null, req.vehicleId(), false);
        TransportStaffProfile staff = requireStaffProfile(orgId, req.staffProfileId());
        if (staff.getStatus() != TransportStaffProfile.Status.ACTIVE) {
            throw conflict("Cannot assign an inactive, suspended or terminated transport staff member");
        }
        User linkedUser = userRepository.findByIdAndOrganizationId(staff.getUserId(), orgId)
                .orElseThrow(() -> conflict("Linked user account no longer exists"));
        if (!Boolean.TRUE.equals(linkedUser.getIsActive()) || Boolean.TRUE.equals(linkedUser.getIsArchived())) {
            throw conflict("Cannot assign a driver/attendant whose School OS user account is deactivated or archived");
        }
        boolean temp = Boolean.TRUE.equals(req.isTemporary());
        if (temp && req.effectiveTo() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Temporary replacement assignments must include an end date");
        }
        assertValidDates(req.effectiveFrom(), req.effectiveTo());

        // Enforce provider ownership boundary
        if (staff.getEmploymentType() == TransportStaffProfile.EmploymentType.CONTRACTED
                && req.providerId() != null && !req.providerId().equals(staff.getProviderId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Contracted staff cannot be assigned under a different provider");
        }
        UUID effectiveProviderId = req.providerId() != null ? req.providerId() : staff.getProviderId();

        if (req.vehicleId() != null) {
            TransportVehicle vehicle = vehicleRepository.findByIdAndOrganizationId(req.vehicleId(), orgId)
                    .orElseThrow(() -> notFound("Vehicle not found"));
            if (vehicle.getStatus() == TransportVehicle.Status.RETIRED
                    || vehicle.getStatus() == TransportVehicle.Status.OUT_OF_SERVICE) {
                throw conflict("Cannot assign staff to a retired or out-of-service vehicle");
            }
            if (vehicle.getOwnershipType() == TransportVehicle.OwnershipType.PROVIDER_OWNED
                    && effectiveProviderId != null && !effectiveProviderId.equals(vehicle.getProviderId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Staff provider scope does not match provider-owned vehicle");
            }
        }

        // Block assignment if any mandatory credential is unverified, rejected, revoked, or expired on effectiveFrom
        List<TransportStaffCredential> creds = credentialRepository
                .findByOrganizationIdAndStaffProfileIdOrderByExpiryDateAsc(orgId, staff.getId());
        for (TransportStaffCredential cred : creds) {
            if (Boolean.TRUE.equals(cred.getIsMandatory())) {
                if (cred.getVerificationStatus() != TransportStaffCredential.VerificationStatus.VERIFIED) {
                    throw conflict("Mandatory credential " + cred.getCredentialType() + " is not VERIFIED");
                }
                if (cred.getExpiryDate() != null && cred.getExpiryDate().isBefore(req.effectiveFrom())) {
                    throw conflict("Mandatory credential " + cred.getCredentialType() + " expires before assignment start");
                }
            }
        }

        try {
            TransportStaffAssignment saved = staffAssignmentRepository.saveAndFlush(TransportStaffAssignment.builder()
                    .organizationId(orgId).branchId(branchId).providerId(effectiveProviderId)
                    .staffProfileId(staff.getId()).vehicleId(req.vehicleId())
                    .assignmentRole(req.assignmentRole()).isTemporary(temp)
                    .status(TransportStaffAssignment.Status.ACTIVE)
                    .effectiveFrom(req.effectiveFrom()).effectiveTo(req.effectiveTo())
                    .reason(trimOrNull(req.reason())).assignedBy(actor.userId()).build());
            recordAssignmentHistory(orgId, branchId, saved.getId(), "CREATED", null, "ACTIVE",
                    "Assigned as " + saved.getAssignmentRole() + (temp ? " (temporary)" : ""), actor.userId());
            auditService.recordForOrganization(orgId, branchId, actor.userId(),
                    "TRANSPORT_STAFF_ASSIGNED", "TRANSPORT_STAFF_ASSIGNMENT", saved.getId(),
                    "staffId=" + staff.getId() + ",role=" + saved.getAssignmentRole() + ",temp=" + temp);
            return toStaffAssignmentResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("Overlapping active assignment detected for this staff member or vehicle primary driver slot");
        }
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public StaffAssignmentResponse endStaffAssignment(UUID orgId, UUID branchId, UUID assignmentId, EndAssignmentRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_ASSIGNMENT_MANAGE", null, null, false);
        TransportStaffAssignment a = staffAssignmentRepository.findByIdAndOrganizationId(assignmentId, orgId)
                .orElseThrow(() -> notFound("Staff assignment not found"));
        if (!branchId.equals(a.getBranchId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Assignment belongs to another branch");
        }
        LocalDate end = req.effectiveTo() != null ? req.effectiveTo() : LocalDate.now();
        assertValidDates(a.getEffectiveFrom(), end);
        String prev = a.getStatus().name();
        a.setEffectiveTo(end);
        a.setStatus(TransportStaffAssignment.Status.ENDED);
        TransportStaffAssignment saved = staffAssignmentRepository.saveAndFlush(a);
        recordAssignmentHistory(orgId, branchId, saved.getId(), "ENDED", prev, "ENDED",
                req.reason() != null && !req.reason().isBlank() ? req.reason().trim() : "Assignment ended", actor.userId());
        return toStaffAssignmentResponse(saved);
    }

    // ---------------- Provider-Independent GPS Device Metadata ----------------

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<GpsDeviceResponse> listGpsDevices(UUID orgId, UUID branchId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_VEHICLE_VIEW");
        return gpsDeviceRepository.findByOrganizationIdOrderByLabelAsc(orgId).stream()
                .filter(d -> d.getBranchId() == null || branchId.equals(d.getBranchId()))
                .map(this::toGpsDeviceResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public GpsDeviceResponse registerGpsDevice(UUID orgId, UUID branchId, RegisterGpsDeviceRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_GPS_CONFIG_MANAGE", null, null, false);
        if (req.providerId() != null) requireProvider(orgId, req.providerId());
        UUID scopeBranch = req.branchId() != null ? req.branchId() : branchId;
        if (!branchId.equals(scopeBranch)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cannot register GPS device for another branch");
        }
        try {
            TransportGpsDevice saved = gpsDeviceRepository.saveAndFlush(TransportGpsDevice.builder()
                    .organizationId(orgId).branchId(scopeBranch).providerId(req.providerId())
                    .deviceType(req.deviceType()).vendorCode(trimOrNull(req.vendorCode()))
                    .deviceIdentifier(req.deviceIdentifier().trim())
                    .label(req.label().trim())
                    .credentialKeyId(trimOrNull(req.credentialKeyId()))
                    .status(TransportGpsDevice.Status.REGISTERED)
                    .metadata(req.metadata() != null ? req.metadata() : Map.of())
                    .createdBy(actor.userId()).updatedBy(actor.userId()).build());
            auditService.recordForOrganization(orgId, scopeBranch, actor.userId(),
                    "TRANSPORT_GPS_DEVICE_REGISTERED", "TRANSPORT_GPS_DEVICE", saved.getId(),
                    "type=" + saved.getDeviceType() + ",vendor=" + (saved.getVendorCode() == null ? "unspecified" : saved.getVendorCode()));
            return toGpsDeviceResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("GPS device identifier already registered for this device type");
        }
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public GpsDeviceResponse updateGpsDeviceStatus(UUID orgId, UUID branchId, UUID deviceId, UpdateGpsDeviceStatusRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_GPS_CONFIG_MANAGE", null, null, false);
        TransportGpsDevice d = gpsDeviceRepository.findByIdAndOrganizationId(deviceId, orgId)
                .orElseThrow(() -> notFound("GPS device not found"));
        if (d.getBranchId() != null && !branchId.equals(d.getBranchId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "GPS device belongs to another branch");
        }
        d.setStatus(req.status());
        d.setUpdatedBy(actor.userId());
        return toGpsDeviceResponse(gpsDeviceRepository.saveAndFlush(d));
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<VehicleGpsAssignmentResponse> listVehicleGpsBindings(UUID orgId, UUID branchId, UUID vehicleId) {
        accessEvaluator.requireHistoricalRead(orgId, branchId, "TRANSPORT_VEHICLE_VIEW");
        List<TransportVehicleGpsAssignment> rows = vehicleId != null
                ? gpsAssignmentRepository.findByOrganizationIdAndVehicleIdOrderByEffectiveFromDesc(orgId, vehicleId)
                : gpsAssignmentRepository.findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(orgId, branchId);
        return rows.stream().filter(g -> branchId.equals(g.getBranchId())).map(this::toGpsAssignmentResponse).toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public VehicleGpsAssignmentResponse bindGpsDeviceToVehicle(UUID orgId, UUID branchId, BindGpsDeviceRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_GPS_CONFIG_MANAGE",
                ResourceType.TRANSPORT_VEHICLE, req.vehicleId(), false);
        TransportVehicle v = vehicleRepository.findByIdAndOrganizationIdAndHomeBranchId(req.vehicleId(), orgId, branchId)
                .orElseThrow(() -> notFound("Vehicle not found in this branch"));
        TransportGpsDevice d = gpsDeviceRepository.findByIdAndOrganizationId(req.gpsDeviceId(), orgId)
                .orElseThrow(() -> notFound("GPS device not found"));
        if (d.getStatus() == TransportGpsDevice.Status.REVOKED || d.getStatus() == TransportGpsDevice.Status.RETIRED) {
            throw conflict("Cannot bind a revoked or retired GPS device");
        }
        assertValidDates(req.effectiveFrom(), req.effectiveTo());
        try {
            TransportVehicleGpsAssignment saved = gpsAssignmentRepository.saveAndFlush(
                    TransportVehicleGpsAssignment.builder()
                            .organizationId(orgId).branchId(branchId)
                            .vehicleId(v.getId()).gpsDeviceId(d.getId())
                            .isPrimary(Boolean.TRUE.equals(req.isPrimary()))
                            .status(TransportVehicleGpsAssignment.Status.ACTIVE)
                            .effectiveFrom(req.effectiveFrom()).effectiveTo(req.effectiveTo())
                            .notes(trimOrNull(req.notes())).assignedBy(actor.userId()).build());
            gpsHistoryRepository.saveAndFlush(TransportGpsAssignmentHistory.builder()
                    .organizationId(orgId).branchId(branchId).vehicleId(v.getId()).gpsDeviceId(d.getId())
                    .eventType("BOUND").toStatus("ACTIVE")
                    .summary("GPS device metadata bound to vehicle (telemetry ingestion deferred to T4/D10)")
                    .actorUserId(actor.userId()).build());
            return toGpsAssignmentResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("GPS device is already actively bound to another vehicle for these dates");
        }
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public VehicleGpsAssignmentResponse unbindGpsDevice(UUID orgId, UUID branchId, UUID bindingId, EndAssignmentRequest req) {
        AuthenticatedUser actor = accessEvaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_GPS_CONFIG_MANAGE", null, null, false);
        TransportVehicleGpsAssignment b = gpsAssignmentRepository.findByIdAndOrganizationId(bindingId, orgId)
                .orElseThrow(() -> notFound("GPS device binding not found"));
        if (!branchId.equals(b.getBranchId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "GPS binding belongs to another branch");
        }
        LocalDate end = req.effectiveTo() != null ? req.effectiveTo() : LocalDate.now();
        assertValidDates(b.getEffectiveFrom(), end);
        String prev = b.getStatus().name();
        b.setEffectiveTo(end);
        b.setStatus(TransportVehicleGpsAssignment.Status.ENDED);
        TransportVehicleGpsAssignment saved = gpsAssignmentRepository.saveAndFlush(b);
        gpsHistoryRepository.saveAndFlush(TransportGpsAssignmentHistory.builder()
                .organizationId(orgId).branchId(branchId).vehicleId(saved.getVehicleId())
                .gpsDeviceId(saved.getGpsDeviceId()).eventType("UNBOUND")
                .fromStatus(prev).toStatus("ENDED")
                .summary(req.reason() != null && !req.reason().isBlank() ? req.reason().trim() : "Binding ended")
                .actorUserId(actor.userId()).build());
        return toGpsAssignmentResponse(saved);
    }

    // ---------------- Helpers ----------------

    private TransportProvider requireProvider(UUID orgId, UUID providerId) {
        return providerRepository.findByIdAndOrganizationId(providerId, orgId)
                .orElseThrow(() -> notFound("Transport provider not found"));
    }

    private TransportStaffProfile requireStaffProfile(UUID orgId, UUID staffProfileId) {
        return staffProfileRepository.findByIdAndOrganizationId(staffProfileId, orgId)
                .orElseThrow(() -> notFound("Transport staff profile not found"));
    }

    private void recordStaffHistory(UUID orgId, UUID branchId, UUID staffId,
                                    String eventType, String fromStatus, String toStatus, String summary, UUID actorId) {
        staffHistoryRepository.saveAndFlush(TransportStaffHistory.builder()
                .organizationId(orgId).branchId(branchId).staffProfileId(staffId)
                .eventType(eventType).fromStatus(fromStatus).toStatus(toStatus)
                .summary(summary).actorUserId(actorId).build());
    }

    private void recordAssignmentHistory(UUID orgId, UUID branchId, UUID assignmentId,
                                         String eventType, String fromStatus, String toStatus, String summary, UUID actorId) {
        staffAssignmentHistoryRepository.saveAndFlush(TransportStaffAssignmentHistory.builder()
                .organizationId(orgId).branchId(branchId).assignmentId(assignmentId)
                .eventType(eventType).fromStatus(fromStatus).toStatus(toStatus)
                .summary(summary).actorUserId(actorId).build());
    }

    private void logStaffAccess(UUID orgId, UUID branchId, UUID staffId, UUID actorId,
                                TransportStaffAccessLog.Action action, TransportStaffAccessLog.Outcome outcome) {
        staffAccessLogRepository.saveAndFlush(TransportStaffAccessLog.builder()
                .organizationId(orgId).branchId(branchId).staffProfileId(staffId)
                .actorUserId(actorId).action(action).outcome(outcome).build());
    }

    private static String maskIdentifier(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String t = raw.trim();
        if (t.length() <= 4) return "****";
        return "*".repeat(Math.min(8, t.length() - 4)) + t.substring(t.length() - 4);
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

    private StaffProfileResponse toStaffProfileResponse(UUID orgId, TransportStaffProfile p) {
        User u = userRepository.findByIdAndOrganizationId(p.getUserId(), orgId).orElse(null);
        String name = u != null ? (u.getFirstName() + " " + u.getLastName()).trim() : "Unknown user";
        boolean active = u != null && Boolean.TRUE.equals(u.getIsActive()) && !Boolean.TRUE.equals(u.getIsArchived());
        return new StaffProfileResponse(p.getId(), p.getUserId(), name, p.getHomeBranchId(),
                p.getStaffRoleType(), p.getEmploymentType(), p.getProviderId(), p.getStatus(), active,
                p.getEmployeeReference(), p.getEmergencyContactName(), p.getEmergencyContactPhone(), p.getCreatedAt());
    }

    private StaffCredentialResponse toCredentialResponse(TransportStaffCredential c) {
        return new StaffCredentialResponse(c.getId(), c.getStaffProfileId(), c.getCredentialType(),
                c.getIssuingJurisdiction(), c.getCredentialNumberMasked(), c.getIssuedDate(), c.getExpiryDate(),
                Boolean.TRUE.equals(c.getIsMandatory()), c.getVerificationStatus(), c.getAttachmentId(),
                c.getVerifiedAt(), c.getVerificationNotes());
    }

    private StaffAssignmentResponse toStaffAssignmentResponse(TransportStaffAssignment a) {
        return new StaffAssignmentResponse(a.getId(), a.getBranchId(), a.getProviderId(), a.getStaffProfileId(),
                a.getVehicleId(), a.getAssignmentRole(), Boolean.TRUE.equals(a.getIsTemporary()),
                a.getStatus(), a.getEffectiveFrom(), a.getEffectiveTo(), a.getReason());
    }

    private GpsDeviceResponse toGpsDeviceResponse(TransportGpsDevice d) {
        return new GpsDeviceResponse(d.getId(), d.getBranchId(), d.getProviderId(), d.getDeviceType(),
                d.getVendorCode(), d.getDeviceIdentifier(), d.getLabel(), d.getCredentialKeyId(),
                d.getStatus(), d.getMetadata(), d.getCreatedAt());
    }

    private VehicleGpsAssignmentResponse toGpsAssignmentResponse(TransportVehicleGpsAssignment b) {
        return new VehicleGpsAssignmentResponse(b.getId(), b.getBranchId(), b.getVehicleId(), b.getGpsDeviceId(),
                Boolean.TRUE.equals(b.getIsPrimary()), b.getStatus(), b.getEffectiveFrom(),
                b.getEffectiveTo(), b.getNotes());
    }
}
