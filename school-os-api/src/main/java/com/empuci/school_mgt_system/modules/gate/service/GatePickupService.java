package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupAuthorizeRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupCancelRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupExceptionalReleaseRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupReleaseRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupVerifyCredentialRequest;
import com.empuci.school_mgt_system.modules.gate.dto.response.PickupAuthorizationResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.PickupCredentialResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.PickupReleaseResponse;
import com.empuci.school_mgt_system.modules.gate.entity.AuthorizedCollector;
import com.empuci.school_mgt_system.modules.gate.entity.GateConfiguration;
import com.empuci.school_mgt_system.modules.gate.entity.GateEvent;
import com.empuci.school_mgt_system.modules.gate.entity.PickupAuthorization;
import com.empuci.school_mgt_system.modules.gate.entity.PickupCredential;
import com.empuci.school_mgt_system.modules.gate.entity.PickupReleaseRecord;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventMethod;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventType;
import com.empuci.school_mgt_system.modules.gate.enums.PickupAuthorizationStatus;
import com.empuci.school_mgt_system.modules.gate.enums.PickupAuthorizationType;
import com.empuci.school_mgt_system.modules.gate.enums.PickupCredentialStatus;
import com.empuci.school_mgt_system.modules.gate.enums.PickupCredentialType;
import com.empuci.school_mgt_system.modules.gate.enums.PickupReleaseMethod;
import com.empuci.school_mgt_system.modules.gate.enums.PickupReleaseStatus;
import com.empuci.school_mgt_system.modules.gate.repository.AuthorizedCollectorRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateConfigurationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateEventRepository;
import com.empuci.school_mgt_system.modules.gate.repository.PickupAuthorizationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.PickupCredentialRepository;
import com.empuci.school_mgt_system.modules.gate.repository.PickupReleaseRecordRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GatePickupService {

    static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int DEFAULT_CREDENTIAL_TTL_MINUTES = 30;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final PickupAuthorizationRepository pickupAuthorizationRepository;
    private final PickupCredentialRepository pickupCredentialRepository;
    private final AuthorizedCollectorRepository authorizedCollectorRepository;
    private final PickupReleaseRecordRepository pickupReleaseRecordRepository;
    private final GateConfigurationRepository gateConfigurationRepository;
    private final GateEventRepository gateEventRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final ParentPortalAccessService parentPortalAccessService;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;
    private final PickupCredentialSecretHasher credentialSecretHasher;
    private final PickupCredentialSecretCipher credentialSecretCipher;
    private final GatePolicyEvaluator gatePolicyEvaluator;

    @Transactional
    public PickupAuthorizationResponse authorize(PickupAuthorizeRequest request, UUID parentUserId) {
        if (request == null || request.studentProfileId() == null || parentUserId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student profile ID is required");
        }
        UUID organizationId = requireOrganizationId();
        if (!parentPortalAccessService.isParentPortalUser(parentUserId, organizationId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Parent portal access is required");
        }
        parentPortalAccessService.requireChildAccess(parentUserId, organizationId, request.studentProfileId());

        StudentProfile student = studentProfileRepository
                .findByIdAndOrganizationId(request.studentProfileId(), organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        Branch branch = student.getBranch();
        if (branch == null || branchRepository.findByIdAndOrganizationId(branch.getId(), organizationId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found");
        }
        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required"));
        User parent = userRepository.findById(parentUserId)
                .filter(user -> user.getOrganization() != null
                        && organizationId.equals(user.getOrganization().getId())
                        && Boolean.TRUE.equals(user.getIsActive())
                        && !Boolean.TRUE.equals(user.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Parent account is unavailable"));

        PickupAuthorizationType authorizationType = parseEnum(
                request.authorizationType(), PickupAuthorizationType.class, PickupAuthorizationType.SELF,
                "Unsupported pickup authorization type");
        int validDays = request.validDays() == null ? 30 : request.validDays();
        if (validDays < 1 || validDays > 30) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Authorization validity must be 1 to 30 days");
        }

        String collectorName;
        String collectorRelationship;
        String collectorPhone;
        if (authorizationType == PickupAuthorizationType.SELF) {
            collectorName = (parent.getFirstName() + " " + parent.getLastName()).trim();
            collectorRelationship = "PARENT";
            collectorPhone = parent.getPhone();
        } else {
            collectorName = requiredText(request.collectorName(), "Collector name is required");
            collectorRelationship = requiredText(request.collectorRelationship(), "Collector relationship is required");
            collectorPhone = request.collectorPhone();
        }

        Instant now = Instant.now();
        Instant authorizationExpiresAt = now.plus(Duration.ofDays(validDays));
        PickupAuthorization authorization = PickupAuthorization.builder()
                .organization(organization)
                .branch(branch)
                .studentProfile(student)
                .parentUser(parent)
                .authorizationType(authorizationType)
                .collectorName(collectorName)
                .collectorRelationship(collectorRelationship)
                .collectorPhone(collectorPhone)
                .authorizationStatus(PickupAuthorizationStatus.ACTIVE)
                .validFrom(now)
                .expiresAt(authorizationExpiresAt)
                .createdBy(parent)
                .build();
        PickupAuthorization savedAuthorization = pickupAuthorizationRepository.save(authorization);

        GateConfiguration configuration = gateConfigurationRepository
                .findByBranchIdAndOrganizationId(branch.getId(), organizationId)
                .orElse(null);
        int ttlMinutes = credentialTtlMinutes(configuration);
        Instant credentialExpiresAt = now.plus(Duration.ofMinutes(ttlMinutes));
        if (credentialExpiresAt.isAfter(authorizationExpiresAt)) {
            credentialExpiresAt = authorizationExpiresAt;
        }
        String secret = randomDigits(credentialLength(
                configuration == null ? null : configuration.getPickupCredentialSecretLength()));
        String credentialCode = randomCredentialCode(
                credentialLength(configuration == null ? null : configuration.getPickupCredentialCodeLength()));
        PickupCredential savedCredential = pickupCredentialRepository.save(PickupCredential.builder()
                .organization(organization)
                .credentialType(PickupCredentialType.PICKUP_QR)
                .tokenHash(credentialSecretHasher.hash(secret))
                .tokenAlgorithm("HMAC-SHA256")
                .credentialId(credentialCode)
                .authorization(savedAuthorization)
                .status(PickupCredentialStatus.ACTIVE)
                .expiresAt(credentialExpiresAt)
                .attempts(0)
                .build());
        savedCredential.setEncryptedSecret(credentialSecretCipher.encrypt(secret,
                PickupCredentialSecretCipher.associatedData(
                        organizationId, branch.getId(), savedAuthorization.getId(), savedCredential.getCredentialId())));

        AuthorizedCollector collector = authorizedCollectorRepository.save(AuthorizedCollector.builder()
                .organization(organization)
                .branch(branch)
                .parentUser(parent)
                .studentProfile(student)
                .authorization(savedAuthorization)
                .collectorName(collectorName)
                .collectorRelationship(collectorRelationship)
                .collectorPhone(collectorPhone)
                .isActive(true)
                .validFrom(now)
                .expiresAt(authorizationExpiresAt)
                .createdBy(parent)
                .build());

        audit(parent, branch.getId(), "PICKUP_AUTHORIZE", "PICKUP_AUTHORIZATION", savedAuthorization.getId(),
                "outcome=SUCCESS; authorizationType=" + authorizationType.name());
        publishGateNotification(savedAuthorization, student, "PICKUP_AUTHORIZATION_CREATED", now, parentUserId);
        return new PickupAuthorizationResponse(
                savedAuthorization.getId(),
                student.getId(),
                parentUserId,
                savedAuthorization.getAuthorizationType().name(),
                savedAuthorization.getCollectorName(),
                savedAuthorization.getCollectorRelationship(),
                savedAuthorization.getCollectorPhone(),
                savedAuthorization.getAuthorizationStatus().name(),
                savedAuthorization.getValidFrom(),
                savedAuthorization.getExpiresAt(),
                savedAuthorization.getCreatedAt(),
                savedCredential.getCredentialId(),
                secret,
                collector.getId());
    }

    @Transactional
    public void cancelAuthorization(UUID authorizationId, PickupCancelRequest request, UUID parentUserId) {
        UUID organizationId = requireOrganizationId();
        if (parentUserId == null || !parentPortalAccessService.isParentPortalUser(parentUserId, organizationId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Parent portal access is required");
        }
        PickupAuthorization authorization = pickupAuthorizationRepository
                .findParentAuthorizationForUpdate(authorizationId, organizationId, parentUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pickup authorization not found"));
        if (authorization.getAuthorizationStatus() != PickupAuthorizationStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pickup authorization is not active");
        }
        String reason = request == null ? null : sanitizeNotes(request.reason());
        authorization.setAuthorizationStatus(PickupAuthorizationStatus.CANCELLED);
        authorization.setCancelledAt(Instant.now());
        authorization.setCancelledReason(reason);
        pickupAuthorizationRepository.save(authorization);
        pickupCredentialRepository.revokeActiveForAuthorization(
                authorizationId, PickupCredentialStatus.ACTIVE, PickupCredentialStatus.REVOKED);
        authorizedCollectorRepository.deactivateForAuthorization(authorizationId);
        audit(authorization.getParentUser(), authorization.getBranch().getId(), "PICKUP_AUTHORIZATION_CANCELLED",
                "PICKUP_AUTHORIZATION", authorizationId, "outcome=SUCCESS; reason=" + (reason == null ? "not_provided" : reason));
        publishGateNotification(authorization, authorization.getStudentProfile(),
                "PICKUP_AUTHORIZATION_CANCELLED", authorization.getCancelledAt(), parentUserId);
    }

    @Transactional
    public PickupCredentialResponse verify(PickupVerifyCredentialRequest request, UUID actingUserId) {
        UUID organizationId = requireOrganizationId();
        UUID branchId = requireBranchId();
        User actor = activeUser(actingUserId, organizationId);
        if (request == null || request.credentialId() == null || request.secret() == null) {
            audit(actor, branchId, "PICKUP_CREDENTIAL_VERIFY_FAILED", "PICKUP_CREDENTIAL", null,
                    "outcome=FAILED; reason=INVALID_INPUT");
            return invalidCredentialResponse(null);
        }
        PickupCredential credential = pickupCredentialRepository
                .findForUpdate(request.credentialId(), organizationId, branchId)
                .orElse(null);
        if (credential == null) {
            audit(actor, branchId, "PICKUP_CREDENTIAL_VERIFY_FAILED", "PICKUP_CREDENTIAL", null,
                    "outcome=FAILED; reason=NOT_FOUND_OR_INVALID");
            return invalidCredentialResponse(null);
        }
        PickupAuthorization authorization = lockAuthorization(credential, organizationId, branchId);
        Instant now = Instant.now();
        if (authorization == null || !matchesCredentialSecret(credential, request.secret())) {
            if (authorization != null) {
                isCredentialValid(credential, authorization, request.secret(), now);
            }
            pickupCredentialRepository.save(credential);
            audit(actor, branchId, "PICKUP_CREDENTIAL_VERIFY_FAILED", "PICKUP_CREDENTIAL",
                    authorization == null ? credential.getId() : authorization.getId(),
                    "outcome=FAILED; reason=NOT_FOUND_OR_INVALID");
            return invalidCredentialResponse(credential);
        }
        boolean usable = isCredentialValid(credential, authorization, request.secret(), now);
        String credentialStatus = usable ? "VALID" : credentialLifecycleStatus(credential, authorization, now);
        if (!usable && "VALID".equals(credentialStatus)) {
            credentialStatus = "INVALID";
        }
        if (!"VALID".equals(credentialStatus)) {
            if ("EXPIRED".equals(credentialStatus)) {
                credential.setStatus(PickupCredentialStatus.EXPIRED);
            }
            pickupCredentialRepository.save(credential);
            audit(actor, branchId, "PICKUP_CREDENTIAL_VERIFY_FAILED", "PICKUP_CREDENTIAL", authorization.getId(),
                    "outcome=FAILED; reason=" + credentialStatus);
            return credentialResponse(credential, authorization, credentialStatus, now);
        }
        pickupCredentialRepository.save(credential);
        audit(actor, branchId, "PICKUP_CREDENTIAL_VERIFIED", "PICKUP_CREDENTIAL", authorization.getId(),
                "outcome=SUCCESS");
        return credentialResponse(credential, authorization, "VALID", now);
    }

    @Transactional(noRollbackFor = PickupCredentialInvalidException.class)
    public PickupReleaseResponse release(PickupReleaseRequest request, UUID actingUserId, UUID branchId) {
        UUID organizationId = requireOrganizationId();
        UUID contextBranchId = requireBranchId();
        User actor = activeUser(actingUserId, organizationId);
        if (branchId == null || !branchId.equals(contextBranchId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Pickup release is limited to the active branch");
        }
        if (request == null || request.credentialId() == null || request.secret() == null) {
            audit(actor, contextBranchId, "PICKUP_RELEASE_FAILED", "PICKUP_CREDENTIAL", null,
                    "outcome=FAILED; reason=INVALID_INPUT");
            throw new PickupCredentialInvalidException();
        }
        PickupCredential credential = pickupCredentialRepository
                .findForUpdate(request.credentialId(), organizationId, contextBranchId)
                .orElse(null);
        if (credential == null) {
            audit(actor, contextBranchId, "PICKUP_RELEASE_FAILED", "PICKUP_CREDENTIAL", null,
                    "outcome=FAILED; reason=NOT_FOUND_OR_INVALID");
            throw new PickupCredentialInvalidException();
        }
        PickupAuthorization authorization = lockAuthorization(credential, organizationId, contextBranchId);
        Instant now = Instant.now();
        if (authorization == null || !isCredentialValid(credential, authorization, request.secret(), now)) {
            pickupCredentialRepository.save(credential);
            audit(actor, contextBranchId, "PICKUP_RELEASE_FAILED", "PICKUP_CREDENTIAL",
                    authorization == null ? credential.getId() : authorization.getId(),
                    "outcome=FAILED; reason=NOT_FOUND_OR_INVALID");
            throw new PickupCredentialInvalidException();
        }

        PickupReleaseMethod releaseMethod = parseEnum(
                request.releaseMethod(), PickupReleaseMethod.class, null, "Unsupported pickup release method");
        if (releaseMethod == PickupReleaseMethod.STAFF_OVERRIDE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported pickup release method");
        }
        StudentProfile student = authorization.getStudentProfile();
        if (student == null
                || student.getOrganization() == null
                || student.getBranch() == null
                || !organizationId.equals(student.getOrganization().getId())
                || !contextBranchId.equals(student.getBranch().getId())
                || Boolean.TRUE.equals(student.getIsArchived())) {
            throw new PickupCredentialInvalidException();
        }
        student = studentProfileRepository.findForGateMovement(student.getId(), contextBranchId, organizationId)
                .orElseThrow(PickupCredentialInvalidException::new);
        if (pickupReleaseRecordRepository.existsByAuthorization_IdAndStatusIn(
                authorization.getId(), Set.of(PickupReleaseStatus.COMPLETED, PickupReleaseStatus.EXCEPTIONAL))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pickup authorization has already been used");
        }

        AuthorizedCollector collector = authorizedCollectorRepository
                .findByIdAndOrganizationIdAndBranchIdAndStudentProfileIdAndAuthorizationIdAndParentUserIdAndIsActiveTrue(
                        request.collectorId(),
                        organizationId,
                        contextBranchId,
                        student.getId(),
                        authorization.getId(),
                        authorization.getParentUser().getId())
                .filter(candidate -> !candidate.getValidFrom().isAfter(now)
                        && candidate.getExpiresAt().isAfter(now))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Collector is not authorized"));
        if (request.collectorName() != null
                && !collector.getCollectorName().equalsIgnoreCase(request.collectorName().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Collector is not authorized");
        }

        GateConfiguration configuration = gateConfigurationRepository
                .findByBranchIdAndOrganizationId(contextBranchId, organizationId)
                .orElse(null);
        boolean collectorVerificationRequired = configuration == null
                || !Boolean.FALSE.equals(configuration.getCollectorVerificationRequired());
        String verificationMethod = request.collectorVerificationMethod() == null
                ? ""
                : request.collectorVerificationMethod().trim();
        if (collectorVerificationRequired && verificationMethod.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Collector verification is required");
        }
        if (verificationMethod.isBlank()) {
            verificationMethod = "NOT_REQUIRED";
        }

        GateEvent latestEvent = gateEventRepository
                .findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDesc(
                        organizationId, contextBranchId, student.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Student is not recorded on campus"));
        if (latestEvent.getEventType() != GateEventType.ARRIVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Student is not recorded on campus");
        }
        GatePolicyEvaluator.Evaluation policyDecision =
                gatePolicyEvaluator.evaluate(student, now, actingUserId);
        if (policyDecision.restrictionMatched()
                || policyDecision.failClosed()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    policyDecision.explanation());
        }
        User staff = userRepository.findById(actingUserId)
                .filter(user -> user.getOrganization() != null
                        && organizationId.equals(user.getOrganization().getId())
                        && Boolean.TRUE.equals(user.getIsActive())
                        && !Boolean.TRUE.equals(user.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Staff account is unavailable"));

        GateEvent departureEvent = gateEventRepository.save(GateEvent.builder()
                .organization(credential.getOrganization())
                .branch(authorization.getBranch())
                .studentProfile(student)
                .eventType(GateEventType.DEPARTURE)
                .eventTime(now)
                .recordedAt(now)
                .method(GateEventMethod.QR)
                .recordedByUser(staff)
                .notes(sanitizeNotes(request.notes()))
                .build());

        PickupReleaseRecord releaseRecord = pickupReleaseRecordRepository.save(PickupReleaseRecord.builder()
                .organization(credential.getOrganization())
                .branch(authorization.getBranch())
                .gateEvent(departureEvent)
                .authorization(authorization)
                .collectorId(collector.getId())
                .collectorName(collector.getCollectorName())
                .collectorVerificationMethod(verificationMethod)
                .releaseMethod(releaseMethod)
                .releaseTime(now)
                .recordingStaff(staff)
                .notes(sanitizeNotes(request.notes()))
                .status(PickupReleaseStatus.COMPLETED)
                .build());

        credential.setStatus(PickupCredentialStatus.CONSUMED);
        credential.setUsedAt(now);
        pickupCredentialRepository.save(credential);
        authorization.setAuthorizationStatus(PickupAuthorizationStatus.COMPLETED);
        pickupAuthorizationRepository.save(authorization);
        try {
            audit(staff, contextBranchId, "PICKUP_RELEASE", "PICKUP_RELEASE", departureEvent.getId(),
                    "outcome=SUCCESS; releaseMethod=" + releaseMethod.name());
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Pickup release audit could not be committed; no release was recorded.");
        }
        publishGateNotification(authorization, student, "PICKUP_RELEASED", now, null);
        return new PickupReleaseResponse(
                releaseRecord.getId(),
                departureEvent.getId(),
                authorization.getId(),
                PickupReleaseStatus.COMPLETED.name(),
                releaseMethod.name(),
                now);
    }

    @Transactional
    public PickupReleaseResponse exceptionalRelease(
            PickupExceptionalReleaseRequest request, UUID actingUserId, UUID branchId) {
        UUID organizationId = requireOrganizationId();
        UUID contextBranchId = requireBranchId();
        if (request == null || request.authorizationId() == null || request.collectorId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Authorization and collector are required");
        }
        if (!contextBranchId.equals(branchId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Pickup release is limited to the active branch");
        }

        PickupAuthorization authorization = pickupAuthorizationRepository
                .findForUpdate(request.authorizationId(), organizationId, contextBranchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pickup authorization not found"));
        Instant now = Instant.now();
        if (authorization.getAuthorizationStatus() != PickupAuthorizationStatus.ACTIVE
                || authorization.getValidFrom() == null
                || authorization.getValidFrom().isAfter(now)
                || authorization.getExpiresAt() == null
                || !authorization.getExpiresAt().isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pickup authorization is not active");
        }

        GateConfiguration configuration = gateConfigurationRepository
                .findByBranchIdAndOrganizationId(contextBranchId, organizationId)
                .orElse(null);
        if (configuration != null && !Boolean.TRUE.equals(configuration.getActive())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Gate is inactive");
        }
        String policy = configuration == null ? "STAFF_ONLY" : configuration.getExceptionalReleasePolicy();
        if (policy == null || !"STAFF_ONLY".equalsIgnoreCase(policy.trim())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Exceptional release is disabled by gate policy");
        }

        StudentProfile linkedStudent = authorization.getStudentProfile();
        if (linkedStudent == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pickup authorization is invalid");
        }
        StudentProfile student = studentProfileRepository
                .findForGateMovement(linkedStudent.getId(), contextBranchId, organizationId)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Pickup authorization is invalid"));
        GateEvent latestEvent = gateEventRepository
                .findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDesc(
                        organizationId, contextBranchId, student.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Student is not recorded on campus"));
        if (latestEvent.getEventType() != GateEventType.ARRIVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Student is not recorded on campus");
        }
        GatePolicyEvaluator.Evaluation policyDecision =
                gatePolicyEvaluator.evaluate(student, now, actingUserId);
        if (!policyDecision.evaluationPersisted()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Policy evaluation audit could not be committed; no exceptional release was recorded.");
        }
        if (!policyDecision.restrictionMatched() && !policyDecision.failClosed()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Exceptional release is only available for a matching restriction or unavailable policy data.");
        }
        if (pickupReleaseRecordRepository.existsByAuthorization_IdAndStatusIn(
                authorization.getId(), Set.of(PickupReleaseStatus.COMPLETED, PickupReleaseStatus.EXCEPTIONAL))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Pickup authorization has already been used");
        }

        AuthorizedCollector collector = authorizedCollectorRepository
                .findByIdAndOrganizationIdAndBranchIdAndStudentProfileIdAndAuthorizationIdAndParentUserIdAndIsActiveTrue(
                        request.collectorId(), organizationId, contextBranchId, student.getId(),
                        authorization.getId(), authorization.getParentUser().getId())
                .filter(candidate -> !candidate.getValidFrom().isAfter(now)
                        && candidate.getExpiresAt().isAfter(now))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Collector is not authorized"));
        if (!collector.getCollectorName().equalsIgnoreCase(request.collectorName().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Collector is not authorized");
        }
        String verificationMethod = request.collectorVerificationMethod().trim();
        if (configuration == null || !Boolean.FALSE.equals(configuration.getCollectorVerificationRequired())) {
            if (verificationMethod.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Collector verification is required");
            }
        } else if (verificationMethod.isBlank()) {
            verificationMethod = "NOT_REQUIRED";
        }

        User staff = userRepository.findById(actingUserId)
                .filter(user -> user.getOrganization() != null
                        && organizationId.equals(user.getOrganization().getId())
                        && Boolean.TRUE.equals(user.getIsActive())
                        && !Boolean.TRUE.equals(user.getIsArchived()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Staff account is unavailable"));

        GateEvent event = gateEventRepository.save(GateEvent.builder()
                .organization(authorization.getOrganization())
                .branch(authorization.getBranch())
                .studentProfile(student)
                .eventType(GateEventType.EXCEPTIONAL_RELEASE)
                .eventTime(now)
                .recordedAt(now)
                .method(GateEventMethod.MANUAL)
                .recordedByUser(staff)
                .notes(sanitizeNotes(request.reason()))
                .build());
        PickupReleaseRecord record = pickupReleaseRecordRepository.save(PickupReleaseRecord.builder()
                .organization(authorization.getOrganization())
                .branch(authorization.getBranch())
                .gateEvent(event)
                .authorization(authorization)
                .collectorId(collector.getId())
                .collectorName(collector.getCollectorName())
                .collectorVerificationMethod(verificationMethod)
                .releaseMethod(PickupReleaseMethod.STAFF_OVERRIDE)
                .releaseTime(now)
                .recordingStaff(staff)
                .notes(sanitizeNotes(request.reason()))
                .status(PickupReleaseStatus.EXCEPTIONAL)
                .build());
        authorization.setAuthorizationStatus(PickupAuthorizationStatus.COMPLETED);
        pickupAuthorizationRepository.save(authorization);
        try {
            audit(staff, contextBranchId, "PICKUP_EXCEPTIONAL_RELEASE", "PICKUP_RELEASE", event.getId(),
                    "outcome=SUCCESS; reason=" + request.reason().trim());
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Exceptional release audit could not be committed; no release was recorded.");
        }
        publishGateNotification(authorization, student, "EXCEPTIONAL_RELEASE", now, null);
        return new PickupReleaseResponse(
                record.getId(), event.getId(), authorization.getId(),
                PickupReleaseStatus.EXCEPTIONAL.name(), PickupReleaseMethod.STAFF_OVERRIDE.name(), now);
    }

    private PickupAuthorization lockAuthorization(
            PickupCredential credential, UUID organizationId, UUID branchId) {
        if (credential.getAuthorization() == null) {
            return null;
        }
        return pickupAuthorizationRepository.findForUpdate(
                credential.getAuthorization().getId(), organizationId, branchId).orElse(null);
    }

    private boolean isCredentialValid(
            PickupCredential credential, PickupAuthorization authorization, String secret, Instant now) {
        if (credential.getStatus() != PickupCredentialStatus.ACTIVE
                || credential.getUsedAt() != null
                || credential.getExpiresAt() == null
                || !credential.getExpiresAt().isAfter(now)) {
            if (credential.getExpiresAt() != null && !credential.getExpiresAt().isAfter(now)) {
                credential.setStatus(PickupCredentialStatus.EXPIRED);
            }
            return false;
        }
        StudentProfile student = authorization.getStudentProfile();
        if (authorization.getAuthorizationStatus() != PickupAuthorizationStatus.ACTIVE
                || authorization.getValidFrom() == null
                || authorization.getValidFrom().isAfter(now)
                || authorization.getExpiresAt() == null
                || !authorization.getExpiresAt().isAfter(now)
                || credential.getOrganization() == null
                || authorization.getOrganization() == null
                || !credential.getOrganization().getId().equals(authorization.getOrganization().getId())
                || authorization.getBranch() == null
                || student == null
                || student.getOrganization() == null
                || student.getBranch() == null
                || Boolean.TRUE.equals(student.getIsArchived())
                || !authorization.getOrganization().getId().equals(student.getOrganization().getId())
                || !authorization.getBranch().getId().equals(student.getBranch().getId())) {
            return false;
        }
        if (credential.getAttempts() != null && credential.getAttempts() >= MAX_FAILED_ATTEMPTS) {
            credential.setStatus(PickupCredentialStatus.REVOKED);
            return false;
        }
        boolean digestValid = matchesCredentialSecret(credential, secret);
        if (!digestValid) {
            int attempts = credential.getAttempts() == null ? 1 : credential.getAttempts() + 1;
            credential.setAttempts(attempts);
            credential.setLastAttemptAt(now);
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                credential.setStatus(PickupCredentialStatus.REVOKED);
            }
        }
        return digestValid;
    }

    private PickupCredentialResponse invalidCredentialResponse(PickupCredential credential) {
        return new PickupCredentialResponse(
                null,
                PickupCredentialType.PICKUP_QR.name(),
                "INVALID",
                null,
                null,
                credential == null ? null : credential.getAttempts(),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);
    }

    private PickupCredentialResponse credentialResponse(
            PickupCredential credential, PickupAuthorization authorization, String status, Instant now) {
        StudentProfile student = authorization.getStudentProfile();
        UUID collectorId = student == null ? null : authorizedCollectorRepository
                .findFirstByAuthorization_IdAndOrganizationIdAndBranchIdAndStudentProfileIdAndParentUserIdAndIsActiveTrue(
                        authorization.getId(), authorization.getOrganization().getId(), authorization.getBranch().getId(),
                        student.getId(), authorization.getParentUser().getId())
                .filter(collector -> !collector.getValidFrom().isAfter(now)
                        && collector.getExpiresAt().isAfter(now))
                .map(AuthorizedCollector::getId)
                .orElse(null);
        return new PickupCredentialResponse(
                credential.getCredentialId(),
                credential.getCredentialType().name(),
                status,
                credential.getExpiresAt(),
                credential.getUsedAt(),
                credential.getAttempts(),
                student == null ? null : student.getId(),
                student == null ? null : ((student.getFirstName() == null ? "" : student.getFirstName())
                        + " " + (student.getLastName() == null ? "" : student.getLastName())).trim(),
                student == null ? null : student.getAdmissionNumber(),
                authorization.getCollectorName(),
                authorization.getCollectorRelationship(),
                student == null || student.getCurrentClassSection() == null
                        ? null : student.getCurrentClassSection().getName(),
                authorization.getId(),
                collectorId);
    }

    private String credentialLifecycleStatus(
            PickupCredential credential, PickupAuthorization authorization, Instant now) {
        if (credential.getUsedAt() != null || credential.getStatus() == PickupCredentialStatus.CONSUMED
                || authorization.getAuthorizationStatus() == PickupAuthorizationStatus.COMPLETED) {
            return "ALREADY_USED";
        }
        if (authorization.getAuthorizationStatus() == PickupAuthorizationStatus.CANCELLED) {
            return "CANCELLED";
        }
        if (credential.getStatus() == PickupCredentialStatus.REVOKED) {
            return "INVALID";
        }
        if (credential.getStatus() == PickupCredentialStatus.EXPIRED
                || credential.getExpiresAt() == null || !credential.getExpiresAt().isAfter(now)
                || authorization.getAuthorizationStatus() == PickupAuthorizationStatus.EXPIRED
                || authorization.getExpiresAt() == null || !authorization.getExpiresAt().isAfter(now)) {
            return "EXPIRED";
        }
        if (credential.getStatus() != PickupCredentialStatus.ACTIVE
                || authorization.getAuthorizationStatus() != PickupAuthorizationStatus.ACTIVE
                || authorization.getValidFrom() == null || authorization.getValidFrom().isAfter(now)) {
            return "INVALID";
        }
        return "VALID";
    }

    private boolean matchesCredentialSecret(PickupCredential credential, String secret) {
        if (secret == null || credential.getTokenHash() == null) {
            return false;
        }
        if ("HMAC-SHA256".equals(credential.getTokenAlgorithm())) {
            return credentialSecretHasher.matches(secret, credential.getTokenHash());
        }
        if ("SHA256".equals(credential.getTokenAlgorithm())) {
            return MessageDigest.isEqual(
                    sha256Hex(secret).getBytes(StandardCharsets.UTF_8),
                    credential.getTokenHash().getBytes(StandardCharsets.UTF_8));
        }
        return false;
    }

    private int credentialTtlMinutes(GateConfiguration configuration) {
        return java.util.Optional.ofNullable(configuration)
                .map(GateConfiguration::getPickupCredentialTtlMinutes)
                .filter(minutes -> minutes != null && minutes > 0 && minutes <= 1440)
                .orElse(DEFAULT_CREDENTIAL_TTL_MINUTES);
    }

    private int credentialLength(Integer configuredLength) {
        return configuredLength != null && configuredLength >= 6 && configuredLength <= 12
                ? configuredLength : 6;
    }

    private String randomCredentialCode(int length) {
        final String alphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder code = new StringBuilder(length);
            for (int i = 0; i < length; i++) {
                code.append(alphabet.charAt(SECURE_RANDOM.nextInt(alphabet.length())));
            }
            String candidate = code.toString();
            if (!pickupCredentialRepository.existsByCredentialId(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate an unused pickup code");
    }

    private String randomDigits(int length) {
        StringBuilder secret = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            secret.append(SECURE_RANDOM.nextInt(10));
        }
        return secret.toString();
    }

    private UUID requireOrganizationId() {
        UUID organizationId = TenantContext.getOrganizationId();
        if (organizationId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        }
        return organizationId;
    }

    private UUID requireBranchId() {
        UUID branchId = BranchContext.getBranchId();
        UUID organizationId = requireOrganizationId();
        if (branchId == null || !branchRepository.existsByIdAndOrganizationId(branchId, organizationId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Branch context is required");
        }
        return branchId;
    }

    private String requiredText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }
        return value.trim();
    }

    private String sanitizeNotes(String value) {
        if (value == null) return null;
        String cleaned = value.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "").trim();
        return cleaned.length() > 2000 ? cleaned.substring(0, 2000) : cleaned;
    }

    private <E extends Enum<E>> E parseEnum(String value, Class<E> enumType, E fallback, String errorMessage) {
        if (value == null || value.isBlank()) {
            if (fallback != null) {
                return fallback;
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, errorMessage);
        }
        try {
            return Enum.valueOf(enumType, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, errorMessage, ex);
        }
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is not available", ex);
        }
    }

    private void audit(User actor, String action, String entityType, UUID entityId) {
        audit(actor, BranchContext.getBranchId(), action, entityType, entityId, "outcome=SUCCESS");
    }

    private void audit(User actor, UUID branchId, String action, String entityType, UUID entityId, String details) {
        auditService.record(actor, branchId, action, entityType, entityId, details);
    }

    private User activeUser(UUID userId, UUID organizationId) {
        if (userId == null) return null;
        return userRepository.findById(userId)
                .filter(user -> user.getOrganization() != null
                        && organizationId.equals(user.getOrganization().getId())
                        && Boolean.TRUE.equals(user.getIsActive())
                        && !Boolean.TRUE.equals(user.getIsArchived()))
                .orElse(null);
    }

    private void publishGateNotification(
            PickupAuthorization authorization, StudentProfile student, String eventType,
            Instant eventTime, UUID recipientUserId) {
        eventPublisher.publishEvent(new GateNotificationEvent(
                authorization.getOrganization().getId(), authorization.getBranch().getId(), student.getId(),
                (student.getFirstName() + " " + student.getLastName()).trim(), eventType, eventTime, recipientUserId));
    }
}
