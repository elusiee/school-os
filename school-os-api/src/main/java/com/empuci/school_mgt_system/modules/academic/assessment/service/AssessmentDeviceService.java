package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentCandidateCodePolicyRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentComputerCreateRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateCodePolicyResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateCredentialResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateAccessResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentComputerCreatedResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentComputerResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentComputerStatusResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentDeviceHeartbeatResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentDeviceEnrollmentCodeResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentDeviceLeaseResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentDeviceCleanupPrepareResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttempt;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidateCodeFormat;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidateCheckIn;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentComputer;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentComputerOperationalStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentDeviceEvent;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentDeviceLease;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentDeviceLeaseStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateCheckInRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentAttemptRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentComputerRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentDeviceEventRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentDeviceLeaseRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.Venue;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.service.StudentIdCardService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AssessmentDeviceService {

    public static final String DEVICE_COOKIE = "schoolos_exam_device";
    public static final String CANDIDATE_COOKIE = "schoolos_exam_candidate";
    public static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(15);
    public static final Duration HEARTBEAT_STALE_AFTER = Duration.ofSeconds(45);

    private static final Duration ENROLLMENT_CODE_LIFETIME = Duration.ofMinutes(10);
    private static final Duration CANDIDATE_CODE_LIFETIME = Duration.ofMinutes(5);
    private static final Duration CREDENTIAL_LOCK_DURATION = Duration.ofMinutes(5);
    private static final int MAX_FAILED_CREDENTIAL_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AssessmentComputerRepository computerRepository;
    private final AssessmentDeviceLeaseRepository leaseRepository;
    private final AssessmentDeviceEventRepository eventRepository;
    private final AssessmentSessionRepository sessionRepository;
    private final AssessmentCandidateRepository candidateRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final AssessmentCandidateCheckInRepository checkInRepository;
    private final OrganizationRepository organizationRepository;
    private final AssessmentCandidateCodeService candidateCodeService;
    private final AssessmentInvigilatorAssignmentAccessService invigilatorAccess;
    private final ScheduleAccessService access;
    private final StudentIdCardService studentIdCardService;
    private final AuditService audit;

    @Transactional
    public AssessmentComputerCreatedResponse createComputer(AssessmentComputerCreateRequest request) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        User actor = access.currentActor();
        Venue venue = access.venue(request.venueId());
        if (!organizationId.equals(venue.getOrganization().getId())
                || !branchId.equals(venue.getBranch().getId())
                || !Boolean.TRUE.equals(venue.getIsActive())
                || !Boolean.TRUE.equals(venue.getIsExamVenue())) {
            throw new ResourceNotFoundException("Active examination venue not found on this branch.");
        }
        if (venue.getCapacity() != null
                && computerRepository.countByVenueId(venue.getId()) >= venue.getCapacity()) {
            throw new ConflictException("The examination venue has reached its registered computer capacity.");
        }
        String code = request.code().trim().toUpperCase(java.util.Locale.ROOT);
        if (computerRepository.existsByOrganizationIdAndBranchIdAndCodeIgnoreCase(
                organizationId, branchId, code)) {
            throw new ConflictException("Computer code is already registered for this branch.");
        }

        OffsetDateTime now = OffsetDateTime.now();
        String enrollmentCode = newSecret();
        AssessmentComputer computer = new AssessmentComputer();
        computer.setId(UUID.randomUUID());
        computer.setOrganization(venue.getOrganization());
        computer.setBranch(venue.getBranch());
        computer.setVenue(venue);
        computer.setCode(code);
        computer.setDisplayName(request.displayName().trim());
        computer.setSeatLabel(normalizeOptional(request.seatLabel()));
        computer.setOperationalStatus(AssessmentComputerOperationalStatus.ACTIVE);
        computer.setEnrollmentCodeHash(hash(enrollmentCode));
        computer.setEnrollmentExpiresAt(now.plus(ENROLLMENT_CODE_LIFETIME));
        computer.setCreatedBy(actor);
        computer = computerRepository.save(computer);
        recordEvent(computer, null, actor, "COMPUTER_REGISTERED", null);
        audit.record(actor, branchId, "ASSESSMENT_COMPUTER_REGISTERED",
                "ASSESSMENT_COMPUTER", computer.getId(), "venueId=" + venue.getId() + "; code=" + code);
        return new AssessmentComputerCreatedResponse(
                toComputerResponse(computer, null, now), enrollmentCode, computer.getEnrollmentExpiresAt());
    }

    @Transactional(readOnly = true)
    public List<AssessmentComputerResponse> listComputers(UUID venueId) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        Venue venue = access.venue(venueId);
        if (!organizationId.equals(venue.getOrganization().getId())
                || !branchId.equals(venue.getBranch().getId())) {
            throw new ResourceNotFoundException("Venue not found on this branch.");
        }
        List<AssessmentComputer> computers = computerRepository
                .findByOrganizationIdAndBranchIdAndVenueIdOrderByCodeAsc(organizationId, branchId, venueId);
        if (computers.isEmpty()) return List.of();
        List<UUID> ids = computers.stream().map(AssessmentComputer::getId).toList();
        Map<UUID, AssessmentDeviceLease> leases = activeLeases(ids);
        OffsetDateTime now = OffsetDateTime.now();
        return computers.stream()
                .map(computer -> toComputerResponse(computer, leases.get(computer.getId()), now))
                .toList();
    }

    @Transactional
    public AssessmentComputerResponse updateOperationalStatus(
            UUID computerId, AssessmentComputerOperationalStatus status, String reason) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        User actor = access.currentActor();
        AssessmentComputer computer = computerRepository.findForUpdate(computerId, organizationId)
                .filter(value -> branchId.equals(value.getBranch().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Examination computer not found."));
        String normalizedReason = normalizeOptional(reason);
        if (status != AssessmentComputerOperationalStatus.ACTIVE
                && (normalizedReason == null || normalizedReason.length() > 500)) {
            throw new IllegalArgumentException("A reason between 1 and 500 characters is required.");
        }
        if (status != AssessmentComputerOperationalStatus.ACTIVE
                && leaseRepository.existsByComputerIdAndStatusNot(
                        computerId, AssessmentDeviceLeaseStatus.RELEASED)) {
            throw new ConflictException("A computer with an active candidate lease cannot be taken out of service.");
        }
        computer.setOperationalStatus(status);
        computer = computerRepository.save(computer);
        recordEvent(computer, null, actor, "COMPUTER_STATUS_CHANGED", normalizedReason);
        audit.record(actor, branchId, "ASSESSMENT_COMPUTER_STATUS_CHANGED",
                "ASSESSMENT_COMPUTER", computerId, status + "; " + normalizedReason);
        return toComputerResponse(computer, null, OffsetDateTime.now());
    }

    @Transactional
    public AssessmentDeviceEnrollmentCodeResponse rotateEnrollmentCode(UUID computerId) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        User actor = access.currentActor();
        AssessmentComputer computer = computerRepository.findForUpdate(computerId, organizationId)
                .filter(value -> branchId.equals(value.getBranch().getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Examination computer not found."));
        if (computer.getOperationalStatus() != AssessmentComputerOperationalStatus.ACTIVE
                || leaseRepository.existsByComputerIdAndStatusNot(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)) {
            throw new ConflictException(
                    "Enrollment credentials cannot be rotated while the computer is unavailable or assigned.");
        }
        OffsetDateTime expiresAt = OffsetDateTime.now().plus(ENROLLMENT_CODE_LIFETIME);
        String code = newSecret();
        computer.setDeviceTokenHash(null);
        computer.setEnrolledAt(null);
        computer.setLastHeartbeatAt(null);
        computer.setEnrollmentCodeHash(hash(code));
        computer.setEnrollmentExpiresAt(expiresAt);
        computerRepository.save(computer);
        recordEvent(computer, null, actor, "DEVICE_ENROLLMENT_CREDENTIAL_ROTATED", null);
        audit.record(actor, branchId, "ASSESSMENT_DEVICE_ENROLLMENT_CREDENTIAL_ROTATED",
                "ASSESSMENT_COMPUTER", computerId, "Enrollment expires at " + expiresAt);
        return new AssessmentDeviceEnrollmentCodeResponse(computerId, code, expiresAt);
    }

    @Transactional
    public EnrollmentResult enroll(UUID organizationId, String oneTimeCode) {
        if (organizationId == null || oneTimeCode == null || oneTimeCode.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Device enrollment code is invalid or expired.");
        }
        OffsetDateTime now = OffsetDateTime.now();
        AssessmentComputer computer = computerRepository
                .findForEnrollment(hash(oneTimeCode.trim()), organizationId)
                .filter(value -> value.getEnrollmentExpiresAt() != null
                        && value.getEnrollmentExpiresAt().isAfter(now)
                        && value.getEnrolledAt() == null
                        && value.getOperationalStatus() == AssessmentComputerOperationalStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Device enrollment code is invalid or expired."));
        String deviceToken = newSecret();
        computer.setEnrollmentCodeHash(null);
        computer.setEnrollmentExpiresAt(null);
        computer.setEnrolledAt(now);
        computer.setDeviceTokenHash(hash(deviceToken));
        computer.setLastHeartbeatAt(now);
        computer = computerRepository.save(computer);
        recordEvent(computer, null, null, "DEVICE_ENROLLED", null);
        return new EnrollmentResult(computer.getId(), deviceToken, toComputerResponse(computer, null, now));
    }

    @Transactional
    public AssessmentDeviceHeartbeatResponse heartbeat(String deviceToken) {
        AssessmentComputer computer = requireDevice(deviceToken, true);
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime previous = computer.getLastHeartbeatAt();
        boolean reconnected = previous == null || previous.plus(HEARTBEAT_STALE_AFTER).isBefore(now);
        computer.setLastHeartbeatAt(now);
        computerRepository.save(computer);
        AssessmentDeviceLease lease = leaseRepository
                .findActiveForComputer(computer.getId(), AssessmentDeviceLeaseStatus.RELEASED).orElse(null);
        if (lease != null) {
            lease.setLastHeartbeatAt(now);
            leaseRepository.save(lease);
        }
        if (reconnected) recordEvent(computer, lease, null, "DEVICE_RECONNECTED", null);
        return heartbeatResponse(computer, lease, now);
    }

    @Transactional
    public OptionalCandidateAccess redeemCandidateCode(String deviceToken, String oneTimeCode) {
        return redeemCandidateCode(deviceToken, oneTimeCode, false);
    }

    @Transactional
    public OptionalCandidateAccess redeemCandidateCode(
            String deviceToken, String oneTimeCode, boolean practiceMode) {
        AssessmentComputer computer = requireDevice(deviceToken, true);
        OffsetDateTime now = OffsetDateTime.now();
        if (computer.getCredentialBlockedUntil() != null
                && computer.getCredentialBlockedUntil().isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Candidate credential entry is temporarily locked.");
        }
        AssessmentDeviceLease lease = leaseRepository
                .findActiveForComputer(computer.getId(), AssessmentDeviceLeaseStatus.RELEASED).orElse(null);
        String submittedCode = oneTimeCode == null ? null : oneTimeCode.trim();
        String normalizedCode = candidateCodeService.normalize(submittedCode);
        boolean validCode = lease != null && matchesCandidateCode(lease, submittedCode, normalizedCode);
        boolean valid = lease != null
                && lease.getStatus() == AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED
                && lease.getAccessCodeHash() != null
                && lease.getAccessCodeExpiresAt() != null
                && lease.getAccessCodeExpiresAt().isAfter(now)
                && validCode
                && checkInRepository.existsById(lease.getCandidate().getId());
        if (!valid) {
            recordCredentialFailure(computer, now);
            return OptionalCandidateAccess.invalid();
        }

        AssessmentSession session = lease.getSession();
        OffsetDateTime expiresAt = sessionEnd(session);
        if (!expiresAt.isAfter(now)) {
            recordCredentialFailure(computer, now);
            return OptionalCandidateAccess.invalid();
        }
        String candidateToken = newSecret();
        lease.setStatus(AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED);
        lease.setAccessCodeHash(null);
        lease.setAccessCodeFormat(null);
        lease.setAccessCodeLength(null);
        lease.setAccessCodeExpiresAt(null);
        lease.setAccessCodeRedeemedAt(now);
        lease.setPracticeMode(practiceMode);
        lease.setCandidateTokenHash(hash(candidateToken));
        lease.setCandidateTokenExpiresAt(expiresAt);
        lease.setLastHeartbeatAt(now);
        computer.setFailedCredentialAttempts((short) 0);
        computer.setCredentialBlockedUntil(null);
        computer.setLastHeartbeatAt(now);
        computerRepository.save(computer);
        leaseRepository.save(lease);
        recordEvent(computer, lease, null, "CANDIDATE_CREDENTIAL_REDEEMED", null);
        return OptionalCandidateAccess.valid(candidateToken,
                new AssessmentCandidateAccessResponse(
                        session.getId(), lease.getCandidate().getId(), expiresAt, practiceMode));
    }

    @Transactional
    public AssessmentDeviceLeaseResponse assignCandidate(
            UUID assessmentId, UUID sessionId, UUID computerId, UUID candidateId, String reason) {
        User actor = access.currentActor();
        AssessmentSession session = requireAssignedSession(assessmentId, sessionId, actor, true);
        AssessmentComputer computer = computerRepository
                .findByIdAndOrganizationIdAndBranchId(computerId, access.organizationId(), access.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Examination computer not found."));
        if (computer.getOperationalStatus() != AssessmentComputerOperationalStatus.ACTIVE
                || computer.getDeviceTokenHash() == null) {
            throw new ConflictException("Only an active, enrolled examination computer can be assigned.");
        }
        if (session.getVenue() == null || !session.getVenue().getId().equals(computer.getVenue().getId())) {
            throw new ConflictException("The computer must belong to the sitting's assigned venue.");
        }
        AssessmentCandidate candidate = candidateRepository
                .findForManualCheckIn(sessionId, candidateId)
                .filter(value -> Boolean.TRUE.equals(value.getIncluded()))
                .orElseThrow(() -> new ResourceNotFoundException("Candidate is not allocated to this sitting."));
        if (!checkInRepository.existsById(candidateId)) {
            throw new ConflictException("The candidate must be checked in before computer assignment.");
        }
        if (leaseRepository.existsByComputerIdAndStatusNot(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)
                || leaseRepository.existsByCandidateIdAndStatusNot(
                candidateId, AssessmentDeviceLeaseStatus.RELEASED)) {
            throw new ConflictException("The candidate or computer already has an active examination lease.");
        }

        AssessmentDeviceLease lease = new AssessmentDeviceLease();
        lease.setId(UUID.randomUUID());
        lease.setOrganizationId(access.organizationId());
        lease.setBranchId(access.branchId());
        lease.setComputer(computer);
        lease.setSession(session);
        lease.setCandidate(candidate);
        lease.setStatus(AssessmentDeviceLeaseStatus.RESERVED);
        lease.setAssignmentReason(normalizeOptional(reason));
        lease.setAssignedBy(actor);
        lease = leaseRepository.saveAndFlush(lease);
        recordEvent(computer, lease, actor, "CANDIDATE_ASSIGNED", normalizeOptional(reason));
        audit.record(actor, access.branchId(), "ASSESSMENT_CANDIDATE_ASSIGNED_TO_COMPUTER",
                "ASSESSMENT_DEVICE_LEASE", lease.getId(),
                "sessionId=" + sessionId + "; candidateId=" + candidateId + "; computerId=" + computerId);
        return toLeaseResponse(lease);
    }

    @Transactional
    public AssessmentDeviceLeaseResponse releaseAssignment(
            UUID assessmentId, UUID sessionId, UUID leaseId, String reason) {
        User actor = access.currentActor();
        if (!Boolean.TRUE.equals(actor.getIsActive()) || Boolean.TRUE.equals(actor.getIsArchived())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only an active school administrator can release an examination assignment.");
        }
        String normalizedReason = normalizeOptional(reason);
        if (normalizedReason == null || normalizedReason.length() > 500) {
            throw new IllegalArgumentException("A release reason between 1 and 500 characters is required.");
        }
        AssessmentDeviceLease lease = leaseRepository
                .findForUpdate(leaseId, access.organizationId(), access.branchId())
                .filter(value -> value.getSession().getId().equals(sessionId)
                        && value.getSession().getVersion() != null
                        && value.getSession().getVersion().getAssessment() != null
                        && value.getSession().getVersion().getAssessment().getId().equals(assessmentId))
                .orElseThrow(() -> new ResourceNotFoundException("Computer assignment not found."));
        AssessmentDeviceLeaseStatus previousStatus = lease.getStatus();
        if (previousStatus != AssessmentDeviceLeaseStatus.RESERVED
                && previousStatus != AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED
                && previousStatus != AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED) {
            throw new ConflictException(
                    "This assignment cannot be released in its current state. Active, submitted, or recovery-required attempts must use the secure recovery workflow.");
        }

        List<AssessmentAttempt> attempts = attemptRepository.findBySessionIdAndCandidateIdOrderByAttemptNumberDesc(
                sessionId, lease.getCandidate().getId());
        if (!attempts.isEmpty()) {
            String attemptStatus = attempts.getFirst().getStatus() == null
                    ? "unknown" : attempts.getFirst().getStatus().name();
            throw new ConflictException(
                    "This candidate has an examination attempt (" + attemptStatus
                            + ") in this sitting. Use the secure attempt recovery workflow; answers and results are preserved.");
        }

        lease.setStatus(AssessmentDeviceLeaseStatus.RELEASED);
        lease.setReleaseConfirmedAt(OffsetDateTime.now());
        lease.setReleasedBy(actor);
        lease.setReleaseReason(normalizedReason);
        lease.setAccessCodeHash(null);
        lease.setAccessCodeFormat(null);
        lease.setAccessCodeLength(null);
        lease.setAccessCodeExpiresAt(null);
        lease.setCandidateTokenHash(null);
        lease.setCandidateTokenExpiresAt(null);
        lease = leaseRepository.saveAndFlush(lease);

        AssessmentComputer computer = lease.getComputer();
        String auditDetails = "assessmentId=" + assessmentId
                + "; sessionId=" + sessionId
                + "; candidateId=" + lease.getCandidate().getId()
                + "; computerId=" + computer.getId()
                + "; previousLeaseStatus=" + previousStatus
                + "; resultingLeaseStatus=" + lease.getStatus()
                + "; reason=" + normalizedReason;
        recordEvent(computer, lease, actor, "ADMIN_ASSIGNMENT_RELEASED", normalizedReason);
        audit.record(actor, access.branchId(), "ASSESSMENT_ASSIGNMENT_RELEASED",
                "ASSESSMENT_DEVICE_LEASE", lease.getId(), auditDetails);
        return toLeaseResponse(lease);
    }

    @Transactional
    public AssessmentCandidateCredentialResponse issueCandidateCode(
            UUID assessmentId, UUID sessionId, UUID leaseId) {
        User actor = access.currentActor();
        requireAssignedSession(assessmentId, sessionId, actor, true);
        AssessmentDeviceLease lease = leaseRepository
                .findForUpdate(leaseId, access.organizationId(), access.branchId())
                .filter(value -> value.getSession().getId().equals(sessionId))
                .orElseThrow(() -> new ResourceNotFoundException("Computer assignment not found."));
        if (lease.getStatus() != AssessmentDeviceLeaseStatus.RESERVED
                && !(lease.getStatus() == AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED
                && lease.getAccessCodeExpiresAt() != null
                && !lease.getAccessCodeExpiresAt().isAfter(OffsetDateTime.now()))) {
            throw new ConflictException("A candidate access code cannot be issued in the current lease state.");
        }
        if (!checkInRepository.existsById(lease.getCandidate().getId())) {
            throw new ConflictException("The candidate must be checked in before access is issued.");
        }
        OffsetDateTime now = OffsetDateTime.now();
        Organization organization = organizationRepository.findByIdWithLock(lease.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("School not found."));
        AssessmentCandidateCodeFormat format = organization.getCandidateAccessCodeFormat() == null
                ? AssessmentCandidateCodeFormat.ALPHANUMERIC
                : organization.getCandidateAccessCodeFormat();
        int length = organization.getCandidateAccessCodeLength() == null
                ? 6 : organization.getCandidateAccessCodeLength();
        String code = newUniqueCandidateCode(organization.getId(), format, length, now);
        lease.setStatus(AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED);
        lease.setAccessCodeHash(candidateCodeService.hash(code));
        lease.setAccessCodeFormat(format);
        lease.setAccessCodeLength(length);
        lease.setAccessCodeIssuedAt(now);
        lease.setAccessCodeExpiresAt(now.plus(CANDIDATE_CODE_LIFETIME));
        lease.setCandidateTokenHash(null);
        lease.setCandidateTokenExpiresAt(null);
        leaseRepository.save(lease);
        recordEvent(lease.getComputer(), lease, actor, "CANDIDATE_CREDENTIAL_ISSUED", null);
        audit.record(actor, access.branchId(), "ASSESSMENT_CANDIDATE_CREDENTIAL_ISSUED",
                "ASSESSMENT_DEVICE_LEASE", lease.getId(), "sessionId=" + sessionId);
        return new AssessmentCandidateCredentialResponse(
                lease.getId(), lease.getCandidate().getId(), candidateName(lease.getCandidate()),
                lease.getCandidate().getStudentProfile().getAdmissionNumber(), code,
                format,
                lease.getAccessCodeExpiresAt());
    }

    @Transactional(readOnly = true)
    public AssessmentCandidateCodePolicyResponse candidateCodePolicy() {
        Organization organization = organizationRepository.findById(access.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("School not found."));
        return new AssessmentCandidateCodePolicyResponse(
                organization.getCandidateAccessCodeFormat() == null
                        ? AssessmentCandidateCodeFormat.ALPHANUMERIC
                        : organization.getCandidateAccessCodeFormat(),
                organization.getCandidateAccessCodeLength() == null ? 6 : organization.getCandidateAccessCodeLength());
    }

    @Transactional
    public AssessmentCandidateCodePolicyResponse updateCandidateCodePolicy(
            AssessmentCandidateCodePolicyRequest request) {
        User actor = access.currentActor();
        Organization organization = organizationRepository.findByIdWithLock(access.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("School not found."));
        AssessmentCandidateCodeFormat previous = organization.getCandidateAccessCodeFormat() == null
                ? AssessmentCandidateCodeFormat.ALPHANUMERIC
                : organization.getCandidateAccessCodeFormat();
        int previousLength = organization.getCandidateAccessCodeLength() == null
                ? 6 : organization.getCandidateAccessCodeLength();
        organization.setCandidateAccessCodeFormat(request.format());
        organization.setCandidateAccessCodeLength(request.length());
        organizationRepository.save(organization);
        audit.record(actor, null, "ASSESSMENT_CANDIDATE_CODE_POLICY_UPDATED",
                "ORGANIZATION", organization.getId(),
                "previousFormat=" + previous + ";newFormat=" + request.format()
                        + ";previousLength=" + previousLength + ";newLength=" + request.length());
        return new AssessmentCandidateCodePolicyResponse(request.format(), request.length());
    }

    private String newUniqueCandidateCode(
            UUID organizationId, AssessmentCandidateCodeFormat format, int length, OffsetDateTime now) {
        for (int attempt = 0; attempt < 20; attempt++) {
            String code = candidateCodeService.generate(format, length);
            String digest = candidateCodeService.hash(code);
            if (!leaseRepository.existsByOrganizationIdAndAccessCodeHashAndStatusAndAccessCodeExpiresAtAfter(
                    organizationId, digest, AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED, now)) {
                return code;
            }
        }
        throw new ConflictException("A unique candidate code could not be issued. Retry the request.");
    }

    private boolean matchesCandidateCode(
            AssessmentDeviceLease lease, String submittedCode, String normalizedCode) {
        if (submittedCode == null || lease.getAccessCodeHash() == null) return false;
        if (lease.getAccessCodeFormat() == null) {
            return candidateCodeService.isLegacyCode(submittedCode)
                    && MessageDigest.isEqual(
                            lease.getAccessCodeHash().getBytes(StandardCharsets.US_ASCII),
                            hash(submittedCode).getBytes(StandardCharsets.US_ASCII));
        }
        int codeLength = lease.getAccessCodeLength() == null ? 6 : lease.getAccessCodeLength();
        if (!candidateCodeService.hasValidFormat(
                normalizedCode, lease.getAccessCodeFormat(), codeLength)) return false;
        return MessageDigest.isEqual(
                lease.getAccessCodeHash().getBytes(StandardCharsets.US_ASCII),
                candidateCodeService.hash(normalizedCode).getBytes(StandardCharsets.US_ASCII));
    }

    @Transactional(readOnly = true)
    public List<AssessmentComputerStatusResponse> sessionComputerStatus(UUID assessmentId, UUID sessionId) {
        AssessmentSession session = requireAssignedSession(
                assessmentId, sessionId, access.currentActor(), false);
        if (session.getVenue() == null) return List.of();
        List<AssessmentComputer> computers = computerRepository.findByOrganizationIdAndBranchIdAndVenueIdOrderByCodeAsc(
                access.organizationId(), access.branchId(), session.getVenue().getId());
        if (computers.isEmpty()) return List.of();
        List<UUID> ids = computers.stream().map(AssessmentComputer::getId).toList();
        Map<UUID, AssessmentDeviceLease> leases = activeLeases(ids);
        List<UUID> sameSessionCandidateIds = leases.values().stream()
                .filter(lease -> lease.getSession().getId().equals(sessionId))
                .map(lease -> lease.getCandidate().getId())
                .distinct()
                .toList();
        Map<UUID, AssessmentAttempt> attemptsByCandidate = new HashMap<>();
        if (!sameSessionCandidateIds.isEmpty()) {
            attemptRepository.findBySessionIdAndCandidateIdInOrderByAttemptNumberDesc(
                            sessionId, sameSessionCandidateIds)
                    .forEach(attempt -> attemptsByCandidate.putIfAbsent(
                            attempt.getCandidate().getId(), attempt));
        }
        OffsetDateTime now = OffsetDateTime.now();
        String assessmentName = session.getVersion().getAssessment().getName();
        return computers.stream().map(computer -> {
            AssessmentDeviceLease lease = leases.get(computer.getId());
            boolean sameSession = lease != null && lease.getSession().getId().equals(sessionId);
            String status = liveStatus(computer, lease, now);
            AssessmentCandidate candidate = sameSession ? lease.getCandidate() : null;
            return new AssessmentComputerStatusResponse(
                    computer.getId(), computer.getCode(), computer.getDisplayName(), computer.getSeatLabel(),
                    computer.getVenue().getId(), computer.getVenue().getName(),
                    computer.getOperationalStatus(), status,
                    sameSession ? lease.getId() : null,
                    sameSession ? sessionId : null,
                    sameSession ? assessmentName : null,
                    candidate == null ? null : candidate.getId(),
                    candidate == null ? null : candidateName(candidate),
                    candidate == null ? null : candidate.getStudentProfile().getAdmissionNumber(),
                    sameSession ? lease.getStatus() : null,
                    candidate == null || !attemptsByCandidate.containsKey(candidate.getId())
                            ? null : attemptsByCandidate.get(candidate.getId()).getStatus(),
                    computer.getLastHeartbeatAt(),
                    "AVAILABLE".equals(status));
        }).toList();
    }

    @Transactional
    public void confirmAttemptStarted(UUID candidateId, UUID sessionId, UUID computerId) {
        AssessmentDeviceLease lease = leaseRepository.findActiveForCandidate(
                        candidateId, AssessmentDeviceLeaseStatus.RELEASED)
                .orElseThrow(() -> new ResourceNotFoundException("Candidate computer assignment not found."));
        if (!lease.getSession().getId().equals(sessionId)
                || !lease.getComputer().getId().equals(computerId)
                || lease.getStatus() != AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED
                || lease.getCandidateTokenExpiresAt() == null
                || !lease.getCandidateTokenExpiresAt().isAfter(OffsetDateTime.now())) {
            throw new ConflictException("Candidate access is not valid for this sitting and computer.");
        }
        lease.setStatus(AssessmentDeviceLeaseStatus.IN_USE);
        leaseRepository.save(lease);
        recordEvent(lease.getComputer(), lease, null, "ATTEMPT_STARTED", null);
    }

    @Transactional
    public void confirmAttemptSubmission(UUID candidateId, UUID sessionId, UUID computerId, UUID submissionId) {
        AssessmentDeviceLease lease = leaseRepository.findActiveForCandidate(
                        candidateId, AssessmentDeviceLeaseStatus.RELEASED)
                .orElseThrow(() -> new ResourceNotFoundException("Candidate computer assignment not found."));
        if (!lease.getSession().getId().equals(sessionId)
                || !lease.getComputer().getId().equals(computerId)
                || lease.getStatus() != AssessmentDeviceLeaseStatus.IN_USE
                || submissionId == null) {
            throw new ConflictException("The submitted attempt does not match the active computer lease.");
        }
        OffsetDateTime now = OffsetDateTime.now();
        lease.setStatus(AssessmentDeviceLeaseStatus.SUBMITTED_PENDING_RELEASE);
        lease.setSubmissionReference(submissionId);
        lease.setSubmissionConfirmedAt(now);
        lease.setCandidateTokenHash(null);
        lease.setCandidateTokenExpiresAt(null);
        String cleanupNonce = newSecret();
        lease.setCleanupNonceHash(hash(cleanupNonce));
        lease.setCleanupRequiredAt(now);
        lease.setCleanupNonceExpiresAt(now.plus(Duration.ofMinutes(10)));
        lease.setCleanupCompletedAt(null);
        leaseRepository.save(lease);
        recordEvent(lease.getComputer(), lease, null, "SUBMISSION_LOCKED_PENDING_RELEASE", null);
    }

    @Transactional
    public AssessmentDeviceCleanupPrepareResponse prepareSecureRelease(
            String deviceToken, String candidateToken) {
        AssessmentComputer computer = requireDevice(deviceToken, true);
        AssessmentDeviceLease lease = leaseRepository
                .findActiveForComputer(computer.getId(), AssessmentDeviceLeaseStatus.RELEASED)
                .orElseThrow(() -> new ConflictException("No submitted candidate session is awaiting release."));
        if (lease.getStatus() != AssessmentDeviceLeaseStatus.SUBMITTED_PENDING_RELEASE
                || lease.getSubmissionReference() == null
                || lease.getSubmissionConfirmedAt() == null) {
            throw new ConflictException("A server-confirmed submission is required before computer release.");
        }
        OffsetDateTime now = OffsetDateTime.now();
        String nonce = newSecret();
        lease.setCleanupNonceHash(hash(nonce));
        lease.setCleanupRequiredAt(now);
        lease.setCleanupNonceExpiresAt(now.plus(Duration.ofMinutes(10)));
        lease.setCleanupCompletedAt(null);
        leaseRepository.save(lease);
        recordEvent(computer, lease, null, "CANDIDATE_CLEANUP_REQUIRED",
                lease.getSubmissionReference().toString());
        return new AssessmentDeviceCleanupPrepareResponse(
                lease.getSubmissionReference(), lease.getId(), nonce,
                lease.getCleanupNonceExpiresAt());
    }

    @Transactional
    public AssessmentDeviceHeartbeatResponse confirmSecureRelease(
            String deviceToken, String candidateToken,
            String cleanupNonce, UUID attemptId) {
        AssessmentComputer computer = requireDevice(deviceToken, true);
        AssessmentDeviceLease lease = leaseRepository.findCleanupLeaseForUpdate(
                        computer.getId(), attemptId, List.of(
                                AssessmentDeviceLeaseStatus.SUBMITTED_PENDING_RELEASE,
                                AssessmentDeviceLeaseStatus.RELEASED))
                .orElseThrow(() -> new ConflictException("No submitted candidate session is awaiting release."));
        if (candidateToken != null) {
            throw new ConflictException("Candidate credentials must remain cleared until secure release.");
        }
        if (attemptId == null || !attemptId.equals(lease.getSubmissionReference())) {
            throw new ConflictException("The cleanup confirmation does not belong to the submitted attempt.");
        }
        if (cleanupNonce == null || cleanupNonce.isBlank()
                || lease.getCleanupNonceHash() == null
                || !MessageDigest.isEqual(
                        lease.getCleanupNonceHash().getBytes(StandardCharsets.US_ASCII),
                        hash(cleanupNonce).getBytes(StandardCharsets.US_ASCII))) {
            throw new ConflictException("The cleanup nonce is invalid or unrelated to this device.");
        }
        if (lease.getCleanupNonceExpiresAt() == null
                || !lease.getCleanupNonceExpiresAt().isAfter(OffsetDateTime.now())) {
            throw new ConflictException("The cleanup confirmation has expired.");
        }
        if (lease.getStatus() == AssessmentDeviceLeaseStatus.RELEASED) {
            if (lease.getCleanupCompletedAt() == null) {
                throw new ConflictException("The existing release is missing cleanup completion.");
            }
            return new AssessmentDeviceHeartbeatResponse(
                    computer.getId(), computer.getCode(), computer.getDisplayName(),
                    "AVAILABLE", lease.getId(), OffsetDateTime.now());
        }
        OffsetDateTime now = OffsetDateTime.now();
        lease.setStatus(AssessmentDeviceLeaseStatus.RELEASED);
        lease.setReleaseConfirmedAt(now);
        lease.setReleaseReason("SECURE_DEVICE_RELEASE");
        lease.setCleanupCompletedAt(now);
        lease.setCandidateTokenHash(null);
        lease.setCandidateTokenExpiresAt(null);
        leaseRepository.save(lease);
        computer.setLastHeartbeatAt(now);
        computerRepository.save(computer);
        recordEvent(computer, lease, null, "SECURE_RELEASE_CONFIRMED", null);
        return new AssessmentDeviceHeartbeatResponse(
                computer.getId(), computer.getCode(), computer.getDisplayName(), "AVAILABLE", lease.getId(), now);
    }

    @Transactional
    public AssessmentDeviceLeaseResponse recoverAssignment(
            UUID assessmentId, UUID sessionId, UUID leaseId, UUID replacementComputerId,
            String cardToken, String reason) {
        User actor = access.currentActor();
        requireAssignedSession(assessmentId, sessionId, actor, true);
        String normalizedReason = normalizeOptional(reason);
        if (normalizedReason == null || normalizedReason.length() > 500) {
            throw new IllegalArgumentException("A recovery reason between 1 and 500 characters is required.");
        }
        AssessmentDeviceLease lease = leaseRepository
                .findForUpdate(leaseId, access.organizationId(), access.branchId())
                .filter(value -> value.getSession().getId().equals(sessionId))
                .orElseThrow(() -> new ResourceNotFoundException("Computer assignment not found."));
        AssessmentCandidate candidate = lease.getCandidate();
        var verified = studentIdCardService.verifyActiveCardToken(
                cardToken, access.organizationId(), access.branchId());
        if (!candidate.getStudentProfile().getId().equals(verified.studentProfile().getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "The verified student does not match the assigned candidate.");
        }
        if (lease.getStatus() == AssessmentDeviceLeaseStatus.IN_USE
                || lease.getStatus() == AssessmentDeviceLeaseStatus.SUBMITTED_PENDING_RELEASE) {
            lease.setStatus(AssessmentDeviceLeaseStatus.RECOVERY_REQUIRED);
            lease.setCandidateTokenHash(null);
            lease.setCandidateTokenExpiresAt(null);
            lease = leaseRepository.save(lease);
            recordEvent(lease.getComputer(), lease, actor, "ACTIVE_ATTEMPT_RECOVERY_REQUIRED", normalizedReason);
            audit.record(actor, access.branchId(), "ASSESSMENT_ACTIVE_ATTEMPT_RECOVERY_REQUIRED",
                    "ASSESSMENT_DEVICE_LEASE", lease.getId(), normalizedReason);
            return toLeaseResponse(lease);
        }
        if (lease.getStatus() != AssessmentDeviceLeaseStatus.RESERVED
                && lease.getStatus() != AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED
                && lease.getStatus() != AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED
                && lease.getStatus() != AssessmentDeviceLeaseStatus.RECOVERY_REQUIRED) {
            throw new ConflictException("This computer assignment cannot be recovered in its current state.");
        }
        OffsetDateTime now = OffsetDateTime.now();
        lease.setStatus(AssessmentDeviceLeaseStatus.RELEASED);
        lease.setReleaseConfirmedAt(now);
        lease.setReleasedBy(actor);
        lease.setReleaseReason(normalizedReason);
        lease.setAccessCodeHash(null);
        lease.setAccessCodeFormat(null);
        lease.setAccessCodeLength(null);
        lease.setAccessCodeExpiresAt(null);
        lease.setCandidateTokenHash(null);
        lease.setCandidateTokenExpiresAt(null);
        leaseRepository.saveAndFlush(lease);
        recordEvent(lease.getComputer(), lease, actor, "ASSIGNMENT_RECOVERED", normalizedReason);
        audit.record(actor, access.branchId(), "ASSESSMENT_ASSIGNMENT_RECOVERED",
                "ASSESSMENT_DEVICE_LEASE", lease.getId(), normalizedReason);
        return assignCandidate(assessmentId, sessionId, replacementComputerId,
                candidate.getId(), normalizedReason);
    }

    @Transactional(readOnly = true)
    public AssessmentDeviceLease requireCandidateAccess(
            String candidateToken, String deviceToken) {
        return requireCandidateAccess(candidateToken, deviceToken, null);
    }

    @Transactional(readOnly = true)
    public AssessmentDeviceLease requireCandidateAccess(
            String candidateToken, String deviceToken, UUID sessionId) {
        AssessmentComputer computer = requireDevice(deviceToken, false);
        AssessmentDeviceLease lease = leaseRepository
                .findFirstByComputerIdAndStatusNotOrderByAssignedAtDesc(
                        computer.getId(), AssessmentDeviceLeaseStatus.RELEASED)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Candidate access is invalid for this device."));
        validateCandidateAccess(lease, candidateToken, sessionId);
        return lease;
    }

    @Transactional
    public AssessmentDeviceLease requireCandidateAccessForAttempt(
            String candidateToken, String deviceToken, UUID sessionId) {
        AssessmentComputer computer = requireDevice(deviceToken, true);
        AssessmentDeviceLease lease = leaseRepository
                .findActiveForComputer(computer.getId(), AssessmentDeviceLeaseStatus.RELEASED)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Candidate access is invalid for this device."));
        validateCandidateAccess(lease, candidateToken, sessionId);
        return lease;
    }

    private void validateCandidateAccess(
            AssessmentDeviceLease lease, String candidateToken, UUID sessionId) {
        boolean valid = candidateToken != null
                && (sessionId == null || lease.getSession().getId().equals(sessionId))
                && lease.getCandidateTokenHash() != null
                && lease.getCandidateTokenExpiresAt() != null
                && lease.getCandidateTokenExpiresAt().isAfter(OffsetDateTime.now())
                && (lease.getStatus() == AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED
                || lease.getStatus() == AssessmentDeviceLeaseStatus.IN_USE)
                && MessageDigest.isEqual(
                        lease.getCandidateTokenHash().getBytes(StandardCharsets.US_ASCII),
                        hash(candidateToken).getBytes(StandardCharsets.US_ASCII));
        if (!valid) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Candidate access is invalid for this device.");
        }
    }

    private AssessmentSession requireAssignedSession(
            UUID assessmentId, UUID sessionId, User actor, boolean requireScheduled) {
        AssessmentSession session = invigilatorAccess.requireAssignedSession(
                assessmentId, sessionId, actor);
        Assessment assessment = session.getVersion().getAssessment();
        if (requireScheduled && (!Boolean.TRUE.equals(assessment.getIsActive())
                || session.getVersion().getStatus() != AssessmentVersionStatus.PUBLISHED
                || session.getStatus() != AssessmentSessionStatus.SCHEDULED)) {
            throw new ConflictException("The sitting must be active, published and scheduled.");
        }
        return session;
    }

    private AssessmentComputer requireDevice(String token, boolean lock) {
        if (token == null || token.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Registered device authentication is required.");
        }
        String tokenHash = hash(token);
        AssessmentComputer computer = (lock
                ? computerRepository.findForUpdateByDeviceTokenHash(tokenHash)
                : computerRepository.findByDeviceTokenHash(tokenHash))
                .filter(value -> value.getOperationalStatus() == AssessmentComputerOperationalStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Registered device authentication is invalid."));
        UUID tenantId = TenantContext.getOrganizationId();
        if (tenantId != null && !tenantId.equals(computer.getOrganization().getId())) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Registered device authentication is invalid.");
        }
        return computer;
    }

    private void recordCredentialFailure(AssessmentComputer computer, OffsetDateTime now) {
        short failures = (short) Math.min(
                MAX_FAILED_CREDENTIAL_ATTEMPTS, computer.getFailedCredentialAttempts() + 1);
        computer.setFailedCredentialAttempts(failures);
        if (failures >= MAX_FAILED_CREDENTIAL_ATTEMPTS) {
            computer.setCredentialBlockedUntil(now.plus(CREDENTIAL_LOCK_DURATION));
        }
        computerRepository.save(computer);
    }

    private Map<UUID, AssessmentDeviceLease> activeLeases(List<UUID> computerIds) {
        Map<UUID, AssessmentDeviceLease> leases = new HashMap<>();
        leaseRepository.findByComputerIdInAndStatusNot(computerIds, AssessmentDeviceLeaseStatus.RELEASED)
                .forEach(lease -> leases.put(lease.getComputer().getId(), lease));
        return leases;
    }

    private AssessmentComputerResponse toComputerResponse(
            AssessmentComputer computer, AssessmentDeviceLease lease, OffsetDateTime now) {
        return new AssessmentComputerResponse(
                computer.getId(),
                computer.getVenue().getId(),
                computer.getVenue().getName(),
                computer.getCode(),
                computer.getDisplayName(),
                computer.getSeatLabel(),
                computer.getOperationalStatus(),
                liveStatus(computer, lease, now),
                computer.getEnrolledAt() != null && computer.getDeviceTokenHash() != null,
                computer.getLastHeartbeatAt());
    }

    private String liveStatus(AssessmentComputer computer, AssessmentDeviceLease lease, OffsetDateTime now) {
        if (computer.getOperationalStatus() == AssessmentComputerOperationalStatus.MAINTENANCE) {
            return "UNAVAILABLE_MAINTENANCE";
        }
        if (computer.getOperationalStatus() == AssessmentComputerOperationalStatus.RETIRED) {
            return "UNAVAILABLE_RETIRED";
        }
        if (computer.getEnrolledAt() == null || computer.getDeviceTokenHash() == null) return "UNKNOWN";
        if (computer.getLastHeartbeatAt() == null
                || computer.getLastHeartbeatAt().plus(HEARTBEAT_STALE_AFTER).isBefore(now)) {
            return "DISCONNECTED";
        }
        if (lease == null) return "AVAILABLE";
        return switch (lease.getStatus()) {
            case RESERVED, CREDENTIAL_ISSUED -> "RESERVED";
            case CREDENTIAL_REDEEMED, IN_USE -> "IN_USE";
            case SUBMITTED_PENDING_RELEASE -> "SUBMITTED_PENDING_RELEASE";
            case RECOVERY_REQUIRED -> "RECOVERY_REQUIRED";
            case RELEASED -> "AVAILABLE";
        };
    }

    private AssessmentDeviceHeartbeatResponse heartbeatResponse(
            AssessmentComputer computer, AssessmentDeviceLease lease, OffsetDateTime now) {
        if (lease == null) {
            return new AssessmentDeviceHeartbeatResponse(
                    computer.getId(), computer.getCode(), computer.getDisplayName(),
                    liveStatus(computer, null, now), null, now,
                    null, null, null, null, null, null, false, null);
        }

        AssessmentAttempt leaseAttempt = attemptRepository
                .findBySessionIdAndCandidateIdOrderByAttemptNumberDesc(
                        lease.getSession().getId(), lease.getCandidate().getId())
                .stream()
                .filter(attempt -> lease.getId().equals(attempt.getDeviceLeaseId()))
                .findFirst()
                .orElse(null);
        boolean practiceMode = Boolean.TRUE.equals(lease.getPracticeMode());
        boolean attemptPracticeMode = leaseAttempt != null && Boolean.TRUE.equals(leaseAttempt.getIsPractice());
        boolean modeMismatch = leaseAttempt != null && lease.getPracticeMode() != null
                && practiceMode != attemptPracticeMode;
        boolean recoveryRequired = modeMismatch;
        String recoveryMessage = modeMismatch
                ? "The assignment mode conflicts with its attempt. Stop here and ask an assessment administrator to use secure recovery."
                : null;

        switch (lease.getStatus()) {
            case CREDENTIAL_REDEEMED -> {
                if (leaseAttempt != null) {
                    recoveryRequired = true;
                    recoveryMessage = "This redeemed assignment already has an attempt. Stop here and ask an assessment administrator to use secure recovery.";
                } else if (lease.getPracticeMode() == null) {
                    recoveryRequired = true;
                    recoveryMessage = "This older redeemed assignment has no saved practice/official mode. Ask an assessment administrator to confirm it through secure recovery.";
                }
            }
            case IN_USE -> {
                if (leaseAttempt == null || leaseAttempt.getStatus() != AssessmentAttemptStatus.IN_PROGRESS) {
                    recoveryRequired = true;
                    recoveryMessage = "The device lease is marked in use but has no matching active attempt. Stop here and ask an assessment administrator to use secure recovery.";
                }
            }
            case SUBMITTED_PENDING_RELEASE -> {
                if (leaseAttempt == null || (leaseAttempt.getStatus() != AssessmentAttemptStatus.SUBMITTED
                        && leaseAttempt.getStatus() != AssessmentAttemptStatus.AUTO_SUBMITTED)) {
                    recoveryRequired = true;
                    recoveryMessage = "The submitted lease has no matching completed attempt. Stop here and ask an assessment administrator to use secure recovery.";
                }
            }
            case RECOVERY_REQUIRED -> {
                recoveryRequired = true;
                recoveryMessage = "This assignment requires administrator recovery. Keep the device assigned and contact an assessment administrator.";
            }
            case RESERVED, CREDENTIAL_ISSUED -> {
                if (leaseAttempt != null) {
                    recoveryRequired = true;
                    recoveryMessage = "The assignment state conflicts with an existing attempt. Stop here and ask an assessment administrator to use secure recovery.";
                }
            }
            case RELEASED -> {
                recoveryRequired = true;
                recoveryMessage = "The device lease is released but remains attached to this device. Contact an assessment administrator.";
            }
        }

        Boolean effectivePracticeMode = lease.getPracticeMode();
        if (effectivePracticeMode == null && leaseAttempt != null) {
            effectivePracticeMode = attemptPracticeMode;
        }
        return new AssessmentDeviceHeartbeatResponse(
                computer.getId(), computer.getCode(), computer.getDisplayName(),
                liveStatus(computer, lease, now), lease.getId(), now, lease.getStatus().name(),
                lease.getSession().getId(), lease.getCandidate().getId(), effectivePracticeMode,
                leaseAttempt == null ? null : leaseAttempt.getId(),
                leaseAttempt == null || leaseAttempt.getStatus() == null
                        ? null : leaseAttempt.getStatus().name(),
                recoveryRequired, recoveryMessage);
    }

    private AssessmentDeviceLeaseResponse toLeaseResponse(AssessmentDeviceLease lease) {
        AssessmentCandidate candidate = lease.getCandidate();
        return new AssessmentDeviceLeaseResponse(
                lease.getId(), lease.getComputer().getId(), lease.getComputer().getCode(),
                lease.getSession().getId(), candidate.getId(), candidateName(candidate),
                candidate.getStudentProfile().getAdmissionNumber(), lease.getStatus(), lease.getAssignedAt());
    }

    private void recordEvent(
            AssessmentComputer computer, AssessmentDeviceLease lease, User actor, String type, String reason) {
        AssessmentDeviceEvent event = new AssessmentDeviceEvent();
        event.setId(UUID.randomUUID());
        event.setOrganizationId(computer.getOrganization().getId());
        event.setBranchId(computer.getBranch().getId());
        event.setComputer(computer);
        event.setLease(lease);
        event.setActor(actor);
        event.setEventType(type);
        event.setReason(reason);
        eventRepository.save(event);
    }

    private OffsetDateTime sessionEnd(AssessmentSession session) {
        String timezone = session.getVersion().getAssessment().getBranch().getTimezone();
        ZoneId zone = timezone == null || timezone.isBlank() ? ZoneOffset.UTC : ZoneId.of(timezone);
        var localEnd = session.getAssessmentDate().atTime(session.getEndTime());
        var offsets = zone.getRules().getValidOffsets(localEnd);
        if (offsets.size() != 1) {
            throw new ConflictException("The sitting end time is ambiguous in its branch timezone.");
        }
        ZonedDateTime end = ZonedDateTime.ofStrict(localEnd, offsets.getFirst(), zone);
        return end.toOffsetDateTime();
    }

    private String candidateName(AssessmentCandidate candidate) {
        var student = candidate.getStudentProfile();
        String name = ((student.getFirstName() == null ? "" : student.getFirstName()) + " "
                + (student.getLastName() == null ? "" : student.getLastName())).trim();
        return name.isBlank() ? student.getAdmissionNumber() : name;
    }

    private String newSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String secret) {
        try {
            return java.util.HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private String normalizeOptional(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }

    public record EnrollmentResult(UUID computerId, String deviceToken, AssessmentComputerResponse computer) {
    }

    public record OptionalCandidateAccess(
            boolean valid, String token, AssessmentCandidateAccessResponse response) {
        public static OptionalCandidateAccess invalid() {
            return new OptionalCandidateAccess(false, null, null);
        }

        public static OptionalCandidateAccess valid(
                String token, AssessmentCandidateAccessResponse response) {
            return new OptionalCandidateAccess(true, token, response);
        }
    }
}
