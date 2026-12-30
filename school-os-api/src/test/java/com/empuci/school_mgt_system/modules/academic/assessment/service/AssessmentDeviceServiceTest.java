package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentComputerCreateRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentCandidateCodePolicyRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.service.StudentIdCardService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.Venue;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentDeviceServiceTest {

    @Mock private AssessmentComputerRepository computerRepository;
    @Mock private AssessmentDeviceLeaseRepository leaseRepository;
    @Mock private AssessmentDeviceEventRepository eventRepository;
    @Mock private AssessmentSessionRepository sessionRepository;
    @Mock private AssessmentCandidateRepository candidateRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentCandidateCheckInRepository checkInRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private AssessmentInvigilatorAssignmentAccessService invigilatorAccess;
    @Mock private ScheduleAccessService access;
    @Mock private StudentIdCardService studentIdCardService;
    @Mock private AuditService audit;
    @Spy private AssessmentCandidateCodeService candidateCodeService =
            new AssessmentCandidateCodeService("test-only-candidate-code-key-32-bytes-minimum");

    @InjectMocks private AssessmentDeviceService service;

    private final UUID computerId = UUID.randomUUID();
    private final UUID assessmentId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID candidateId = UUID.randomUUID();
    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final String deviceToken = "device-secret";
    private AssessmentComputer computer;
    private AssessmentDeviceLease lease;
    private AssessmentSession session;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = new Branch();
        branch.setId(branchId);
        branch.setTimezone("UTC");
        branch.setOrganization(organization);
        Venue venue = new Venue();
        venue.setOrganization(organization);
        venue.setBranch(branch);

        computer = new AssessmentComputer();
        computer.setId(computerId);
        computer.setOrganization(organization);
        computer.setBranch(branch);
        computer.setVenue(venue);
        computer.setOperationalStatus(AssessmentComputerOperationalStatus.ACTIVE);

        Assessment assessment = new Assessment();
        assessment.setId(assessmentId);
        assessment.setBranch(branch);
        AssessmentVersion version = new AssessmentVersion();
        version.setAssessment(assessment);
        session = new AssessmentSession();
        session.setId(sessionId);
        session.setVersion(version);
        session.setAssessmentDate(LocalDate.now());
        session.setEndTime(LocalTime.now().plusHours(1));

        StudentProfile student = StudentProfile.builder()
                .id(UUID.randomUUID()).admissionNumber("STU-001")
                .firstName("Ada").lastName("Student").build();
        AssessmentCandidate candidate = AssessmentCandidate.builder()
                .id(candidateId).studentProfile(student).build();
        lease = new AssessmentDeviceLease();
        lease.setComputer(computer);
        lease.setSession(session);
        lease.setCandidate(candidate);
    }

    @Test
    void redeemsCandidateCredentialOnceAndRejectsItsReplay() {
        computer.setDeviceTokenHash(hash(deviceToken));
        lease.setStatus(AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED);
        String oneTimeCode = "A".repeat(43);
        lease.setAccessCodeHash(hash(oneTimeCode));
        lease.setAccessCodeExpiresAt(OffsetDateTime.now().plusMinutes(2));
        when(computerRepository.findForUpdateByDeviceTokenHash(hash(deviceToken)))
                .thenReturn(Optional.of(computer));
        when(leaseRepository.findActiveForComputer(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)).thenReturn(Optional.of(lease));
        when(computerRepository.save(any(AssessmentComputer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(leaseRepository.save(any(AssessmentDeviceLease.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(checkInRepository.existsById(candidateId)).thenReturn(true);

        var first = service.redeemCandidateCode(deviceToken, oneTimeCode);

        assertThat(first.valid()).isTrue();
        assertThat(first.token()).isNotBlank();
        assertThat(lease.getStatus()).isEqualTo(AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED);
        assertThat(lease.getAccessCodeHash()).isNull();
        assertThat(lease.getCandidateTokenHash()).isEqualTo(hash(first.token()));

        var replay = service.redeemCandidateCode(deviceToken, oneTimeCode);

        assertThat(replay.valid()).isFalse();
        assertThat(replay.token()).isNull();
        assertThat(computer.getFailedCredentialAttempts()).isEqualTo((short) 1);
        verify(eventRepository).save(any(AssessmentDeviceEvent.class));
    }

    @Test
    void redeemsNormalizedShortAlphanumericCodeAndPreservesStrongCandidateCredential() {
        computer.setDeviceTokenHash(hash(deviceToken));
        lease.setStatus(AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED);
        lease.setAccessCodeFormat(AssessmentCandidateCodeFormat.ALPHANUMERIC);
        lease.setAccessCodeHash(candidateCodeService.hash("K7M4PX"));
        lease.setAccessCodeExpiresAt(OffsetDateTime.now().plusMinutes(2));
        when(computerRepository.findForUpdateByDeviceTokenHash(hash(deviceToken)))
                .thenReturn(Optional.of(computer));
        when(leaseRepository.findActiveForComputer(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)).thenReturn(Optional.of(lease));
        when(computerRepository.save(any(AssessmentComputer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(leaseRepository.save(any(AssessmentDeviceLease.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(checkInRepository.existsById(candidateId)).thenReturn(true);

        var access = service.redeemCandidateCode(deviceToken, " k7m4px ", true);

        assertThat(access.valid()).isTrue();
        assertThat(access.token()).hasSize(43).isNotEqualTo("K7M4PX");
        assertThat(access.response().practiceMode()).isTrue();
        assertThat(lease.getStatus()).isEqualTo(AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED);
        assertThat(lease.getPracticeMode()).isTrue();
        assertThat(lease.getAccessCodeFormat()).isNull();
        assertThat(lease.getCandidateTokenHash()).isEqualTo(hash(access.token()));
    }

    @Test
    void studentCardQrTokenCannotRedeemTheOneTimeCandidateAccessCode() {
        computer.setDeviceTokenHash(hash(deviceToken));
        lease.setStatus(AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED);
        lease.setAccessCodeFormat(AssessmentCandidateCodeFormat.ALPHANUMERIC);
        lease.setAccessCodeHash(candidateCodeService.hash("K7M4PX"));
        lease.setAccessCodeExpiresAt(OffsetDateTime.now().plusMinutes(2));
        when(computerRepository.findForUpdateByDeviceTokenHash(hash(deviceToken)))
                .thenReturn(Optional.of(computer));
        when(leaseRepository.findActiveForComputer(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)).thenReturn(Optional.of(lease));
        when(computerRepository.save(any(AssessmentComputer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        String originalCodeHash = lease.getAccessCodeHash();

        var result = service.redeemCandidateCode(deviceToken, "A".repeat(44));

        assertThat(result.valid()).isFalse();
        assertThat(result.token()).isNull();
        assertThat(lease.getStatus()).isEqualTo(AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED);
        assertThat(lease.getAccessCodeHash()).isEqualTo(originalCodeHash);
        assertThat(lease.getCandidateTokenHash()).isNull();
        verify(checkInRepository, never()).existsById(candidateId);
        verify(leaseRepository, never()).save(any(AssessmentDeviceLease.class));
    }

    @Test
    void redeemsNumericCodeWithLeadingZeroUsingTheFormatStoredOnLease() {
        computer.setDeviceTokenHash(hash(deviceToken));
        lease.setStatus(AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED);
        lease.setAccessCodeFormat(AssessmentCandidateCodeFormat.NUMERIC);
        lease.setAccessCodeHash(candidateCodeService.hash("001234"));
        lease.setAccessCodeExpiresAt(OffsetDateTime.now().plusMinutes(2));
        when(computerRepository.findForUpdateByDeviceTokenHash(hash(deviceToken)))
                .thenReturn(Optional.of(computer));
        when(leaseRepository.findActiveForComputer(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)).thenReturn(Optional.of(lease));
        when(computerRepository.save(any(AssessmentComputer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(leaseRepository.save(any(AssessmentDeviceLease.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(checkInRepository.existsById(candidateId)).thenReturn(true);

        assertThat(service.redeemCandidateCode(deviceToken, "001234").valid()).isTrue();
    }

    @Test
    void redeemsConfiguredLengthAndRejectsCodesWithAnotherLength() {
        computer.setDeviceTokenHash(hash(deviceToken));
        lease.setStatus(AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED);
        lease.setAccessCodeFormat(AssessmentCandidateCodeFormat.ALPHANUMERIC);
        lease.setAccessCodeLength(9);
        lease.setAccessCodeHash(candidateCodeService.hash("K7M4PX2RT"));
        lease.setAccessCodeExpiresAt(OffsetDateTime.now().plusMinutes(2));
        when(computerRepository.findForUpdateByDeviceTokenHash(hash(deviceToken)))
                .thenReturn(Optional.of(computer));
        when(leaseRepository.findActiveForComputer(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)).thenReturn(Optional.of(lease));
        when(computerRepository.save(any(AssessmentComputer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(leaseRepository.save(any(AssessmentDeviceLease.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(checkInRepository.existsById(candidateId)).thenReturn(true);

        assertThat(service.redeemCandidateCode(deviceToken, "K7M4PX").valid()).isFalse();
        assertThat(lease.getStatus()).isEqualTo(AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED);
        assertThat(service.redeemCandidateCode(deviceToken, "K7M4PX2RT").valid()).isTrue();
        assertThat(lease.getAccessCodeLength()).isNull();
    }

    @Test
    void heartbeatReportsRedeemedVersusInUseAndUsesTheBoundAttemptMode() {
        computer.setDeviceTokenHash(hash(deviceToken));
        computer.setEnrolledAt(OffsetDateTime.now().minusDays(1));
        lease.setId(UUID.randomUUID());
        lease.setStatus(AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED);
        lease.setPracticeMode(true);
        when(computerRepository.findForUpdateByDeviceTokenHash(hash(deviceToken)))
                .thenReturn(Optional.of(computer));
        when(computerRepository.save(any(AssessmentComputer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(leaseRepository.findActiveForComputer(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)).thenReturn(Optional.of(lease));
        when(leaseRepository.save(any(AssessmentDeviceLease.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(attemptRepository.findBySessionIdAndCandidateIdOrderByAttemptNumberDesc(sessionId, candidateId))
                .thenReturn(java.util.List.of());

        var redeemed = service.heartbeat(deviceToken);

        assertThat(redeemed.leaseStatus()).isEqualTo("CREDENTIAL_REDEEMED");
        assertThat(redeemed.practiceMode()).isTrue();
        assertThat(redeemed.sessionId()).isEqualTo(sessionId);
        assertThat(redeemed.candidateId()).isEqualTo(candidateId);
        assertThat(redeemed.recoveryRequired()).isFalse();

        AssessmentAttempt active = new AssessmentAttempt();
        active.setId(UUID.randomUUID());
        active.setDeviceLeaseId(lease.getId());
        active.setStatus(AssessmentAttemptStatus.IN_PROGRESS);
        active.setIsPractice(true);
        lease.setStatus(AssessmentDeviceLeaseStatus.IN_USE);
        when(attemptRepository.findBySessionIdAndCandidateIdOrderByAttemptNumberDesc(sessionId, candidateId))
                .thenReturn(java.util.List.of(active));

        var inUse = service.heartbeat(deviceToken);

        assertThat(inUse.leaseStatus()).isEqualTo("IN_USE");
        assertThat(inUse.attemptId()).isEqualTo(active.getId());
        assertThat(inUse.attemptStatus()).isEqualTo("IN_PROGRESS");
        assertThat(inUse.practiceMode()).isTrue();
        assertThat(inUse.recoveryRequired()).isFalse();
    }

    @Test
    void heartbeatRequiresRecoveryForInUseLeaseWithoutItsActiveAttempt() {
        computer.setDeviceTokenHash(hash(deviceToken));
        computer.setEnrolledAt(OffsetDateTime.now().minusDays(1));
        lease.setId(UUID.randomUUID());
        lease.setStatus(AssessmentDeviceLeaseStatus.IN_USE);
        lease.setPracticeMode(false);
        when(computerRepository.findForUpdateByDeviceTokenHash(hash(deviceToken)))
                .thenReturn(Optional.of(computer));
        when(computerRepository.save(any(AssessmentComputer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(leaseRepository.findActiveForComputer(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)).thenReturn(Optional.of(lease));
        when(leaseRepository.save(any(AssessmentDeviceLease.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(attemptRepository.findBySessionIdAndCandidateIdOrderByAttemptNumberDesc(sessionId, candidateId))
                .thenReturn(java.util.List.of());

        var heartbeat = service.heartbeat(deviceToken);

        assertThat(heartbeat.recoveryRequired()).isTrue();
        assertThat(heartbeat.recoveryMessage()).contains("no matching active attempt");
    }

    @Test
    void issuesUniqueSixCharacterCodeUsingTheOrganizationPolicy() {
        prepareCredentialIssue(AssessmentCandidateCodeFormat.ALPHANUMERIC);

        var response = service.issueCandidateCode(assessmentId, sessionId, lease.getId());

        assertThat(response.oneTimeCode()).matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}");
        assertThat(response.codeFormat()).isEqualTo(AssessmentCandidateCodeFormat.ALPHANUMERIC);
        assertThat(lease.getAccessCodeHash()).isEqualTo(candidateCodeService.hash(response.oneTimeCode()));
        assertThat(lease.getAccessCodeFormat()).isEqualTo(AssessmentCandidateCodeFormat.ALPHANUMERIC);
        assertThat(lease.getAccessCodeLength()).isEqualTo(6);
        verify(leaseRepository).existsByOrganizationIdAndAccessCodeHashAndStatusAndAccessCodeExpiresAtAfter(
                eq(organizationId), anyString(), eq(AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED), any());
    }

    @Test
    void issuesConfiguredCandidateCodeLengthAndPersistsLengthForRedemption() {
        prepareCredentialIssue(AssessmentCandidateCodeFormat.ALPHANUMERIC);
        Organization organization = new Organization();
        organization.setId(organizationId);
        organization.setCandidateAccessCodeFormat(AssessmentCandidateCodeFormat.ALPHANUMERIC);
        organization.setCandidateAccessCodeLength(9);
        when(organizationRepository.findByIdWithLock(organizationId)).thenReturn(Optional.of(organization));

        var response = service.issueCandidateCode(assessmentId, sessionId, lease.getId());

        assertThat(response.oneTimeCode()).matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{9}");
        assertThat(lease.getAccessCodeLength()).isEqualTo(9);
    }

    @Test
    void retriesAnActiveCodeCollisionBeforePersistingTheNewCode() {
        prepareCredentialIssue(AssessmentCandidateCodeFormat.ALPHANUMERIC);
        doReturn("AAAAAA", "BBBBBB").when(candidateCodeService)
                .generate(AssessmentCandidateCodeFormat.ALPHANUMERIC, 6);
        when(leaseRepository.existsByOrganizationIdAndAccessCodeHashAndStatusAndAccessCodeExpiresAtAfter(
                eq(organizationId), anyString(), eq(AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED), any()))
                .thenReturn(true, false);

        var response = service.issueCandidateCode(assessmentId, sessionId, lease.getId());

        assertThat(response.oneTimeCode()).isEqualTo("BBBBBB");
        verify(leaseRepository, org.mockito.Mockito.times(2))
                .existsByOrganizationIdAndAccessCodeHashAndStatusAndAccessCodeExpiresAtAfter(
                        eq(organizationId), anyString(),
                        eq(AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED), any());
    }

    @Test
    void numericOnlyPolicyIsOrganizationScopedAndAudited() {
        User actor = new User();
        Organization organization = new Organization();
        organization.setId(organizationId);
        organization.setCandidateAccessCodeFormat(AssessmentCandidateCodeFormat.ALPHANUMERIC);
        organization.setCandidateAccessCodeLength(6);
        when(access.organizationId()).thenReturn(organizationId);
        when(access.currentActor()).thenReturn(actor);
        when(organizationRepository.findByIdWithLock(organizationId)).thenReturn(Optional.of(organization));

        var response = service.updateCandidateCodePolicy(
                new AssessmentCandidateCodePolicyRequest(AssessmentCandidateCodeFormat.NUMERIC, 8));

        assertThat(response.format()).isEqualTo(AssessmentCandidateCodeFormat.NUMERIC);
        assertThat(response.length()).isEqualTo(8);
        assertThat(organization.getCandidateAccessCodeFormat()).isEqualTo(AssessmentCandidateCodeFormat.NUMERIC);
        assertThat(organization.getCandidateAccessCodeLength()).isEqualTo(8);
        verify(audit).record(eq(actor), eq(null), eq("ASSESSMENT_CANDIDATE_CODE_POLICY_UPDATED"),
                eq("ORGANIZATION"), eq(organizationId), anyString());
    }

    @Test
    void releasesRedeemedAssignmentOnlyWhenNoAttemptExistsAndPreservesCandidateRecords() {
        User actor = new User();
        actor.setIsActive(true);
        actor.setIsArchived(false);
        prepareRelease(AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED, actor);
        lease.setAccessCodeHash("access-digest");
        lease.setAccessCodeFormat(AssessmentCandidateCodeFormat.ALPHANUMERIC);
        lease.setCandidateTokenHash("candidate-digest");
        lease.setCandidateTokenExpiresAt(OffsetDateTime.now().plusMinutes(10));
        when(attemptRepository.findBySessionIdAndCandidateIdOrderByAttemptNumberDesc(sessionId, candidateId))
                .thenReturn(java.util.List.of());
        when(leaseRepository.saveAndFlush(any(AssessmentDeviceLease.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.releaseAssignment(assessmentId, sessionId, lease.getId(), "Candidate left");

        assertThat(response.status()).isEqualTo(AssessmentDeviceLeaseStatus.RELEASED);
        assertThat(lease.getStatus()).isEqualTo(AssessmentDeviceLeaseStatus.RELEASED);
        assertThat(lease.getReleaseReason()).isEqualTo("Candidate left");
        assertThat(lease.getReleasedBy()).isSameAs(actor);
        assertThat(lease.getAccessCodeHash()).isNull();
        assertThat(lease.getAccessCodeFormat()).isNull();
        assertThat(lease.getCandidateTokenHash()).isNull();
        assertThat(lease.getCandidateTokenExpiresAt()).isNull();
        verify(eventRepository).save(any(AssessmentDeviceEvent.class));
        verify(audit).record(eq(actor), eq(branchId), eq("ASSESSMENT_ASSIGNMENT_RELEASED"),
                eq("ASSESSMENT_DEVICE_LEASE"), eq(lease.getId()),
                org.mockito.ArgumentMatchers.argThat(details -> details.contains("previousLeaseStatus=CREDENTIAL_REDEEMED")
                        && details.contains("resultingLeaseStatus=RELEASED")
                        && details.contains("candidateId=" + candidateId)
                        && details.contains("computerId=" + computerId)
                        && details.contains("reason=Candidate left")));
    }

    @Test
    void refusesOrdinaryReleaseWhenAnAttemptExistsEvenIfLeaseStateWasNotAdvanced() {
        User actor = new User();
        actor.setIsActive(true);
        actor.setIsArchived(false);
        prepareRelease(AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED, actor);
        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setStatus(AssessmentAttemptStatus.IN_PROGRESS);
        when(attemptRepository.findBySessionIdAndCandidateIdOrderByAttemptNumberDesc(sessionId, candidateId))
                .thenReturn(java.util.List.of(attempt));

        assertThatThrownBy(() -> service.releaseAssignment(
                assessmentId, sessionId, lease.getId(), "Network delay"))
                .isInstanceOfSatisfying(ConflictException.class, exception ->
                        assertThat(exception.getMessage()).contains("examination attempt", "answers and results are preserved"));

        assertThat(lease.getStatus()).isEqualTo(AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED);
        verify(leaseRepository, never()).saveAndFlush(any());
        verify(audit, never()).record(any(), any(), anyString(), any(), any(), anyString());
    }

    @Test
    void refusesReleaseForActiveAttemptLeaseStateAndRequiresReason() {
        User actor = new User();
        actor.setIsActive(true);
        actor.setIsArchived(false);
        prepareRelease(AssessmentDeviceLeaseStatus.IN_USE, actor);

        assertThatThrownBy(() -> service.releaseAssignment(
                assessmentId, sessionId, lease.getId(), "Active attempt"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("secure recovery workflow");
        assertThatThrownBy(() -> service.releaseAssignment(
                assessmentId, sessionId, lease.getId(), "  "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("release reason");

        verify(leaseRepository, never()).saveAndFlush(any());
    }

    private void prepareRelease(AssessmentDeviceLeaseStatus status, User actor) {
        lease.setId(UUID.randomUUID());
        lease.setOrganizationId(organizationId);
        lease.setBranchId(branchId);
        lease.setStatus(status);
        when(access.currentActor()).thenReturn(actor);
        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(leaseRepository.findForUpdate(lease.getId(), organizationId, branchId))
                .thenReturn(Optional.of(lease));
    }

    @Test
    void locksCandidateCredentialEntryAfterFiveInvalidCodes() {
        computer.setDeviceTokenHash(hash(deviceToken));
        when(computerRepository.findForUpdateByDeviceTokenHash(hash(deviceToken)))
                .thenReturn(Optional.of(computer));
        when(leaseRepository.findActiveForComputer(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)).thenReturn(Optional.empty());
        when(computerRepository.save(any(AssessmentComputer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        for (int attempt = 0; attempt < 5; attempt++) {
            assertThat(service.redeemCandidateCode(deviceToken, "wrong-code").valid()).isFalse();
        }
        assertThat(computer.getFailedCredentialAttempts()).isEqualTo((short) 5);
        assertThat(computer.getCredentialBlockedUntil()).isAfter(OffsetDateTime.now());
        assertThatThrownBy(() -> service.redeemCandidateCode(deviceToken, "wrong-code"))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
    }

    private void prepareCredentialIssue(AssessmentCandidateCodeFormat format) {
        User actor = new User();
        lease.setId(UUID.randomUUID());
        lease.setOrganizationId(organizationId);
        lease.setBranchId(branchId);
        lease.setStatus(AssessmentDeviceLeaseStatus.RESERVED);
        Assessment assessment = session.getVersion().getAssessment();
        assessment.setIsActive(true);
        session.getVersion().setStatus(AssessmentVersionStatus.PUBLISHED);
        when(access.currentActor()).thenReturn(actor);
        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(invigilatorAccess.requireAssignedSession(assessmentId, sessionId, actor)).thenReturn(session);
        when(leaseRepository.findForUpdate(lease.getId(), organizationId, branchId))
                .thenReturn(Optional.of(lease));
        when(checkInRepository.existsById(candidateId)).thenReturn(true);
        Organization organization = new Organization();
        organization.setId(organizationId);
        organization.setCandidateAccessCodeFormat(format);
        when(organizationRepository.findByIdWithLock(organizationId)).thenReturn(Optional.of(organization));
        when(leaseRepository.save(any(AssessmentDeviceLease.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void consumesEnrollmentCodeAndIssuesAHashedDeviceCredential() {
        String enrollmentCode = "one-time-enrollment";
        computer.setCode("LAB-01");
        computer.setDisplayName("Lab computer 1");
        computer.setEnrollmentCodeHash(hash(enrollmentCode));
        computer.setEnrollmentExpiresAt(OffsetDateTime.now().plusMinutes(5));
        when(computerRepository.findForEnrollment(hash(enrollmentCode), organizationId))
                .thenReturn(Optional.of(computer), Optional.empty());
        when(computerRepository.save(any(AssessmentComputer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var enrolled = service.enroll(organizationId, enrollmentCode);

        assertThat(enrolled.deviceToken()).isNotBlank();
        assertThat(computer.getEnrollmentCodeHash()).isNull();
        assertThat(computer.getDeviceTokenHash()).isEqualTo(hash(enrolled.deviceToken()));
        assertThat(computer.getEnrolledAt()).isNotNull();
        assertThatThrownBy(() -> service.enroll(organizationId, enrollmentCode))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void rejectsInvalidEnrollmentCode() {
        when(computerRepository.findForEnrollment(hash("invalid-enrollment"), organizationId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.enroll(organizationId, "invalid-enrollment"))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void heartbeatAllowsTheOwningTenantAndRejectsAnotherTenant() {
        computer.setCode("LAB-01");
        computer.setDisplayName("Lab computer 1");
        computer.setEnrolledAt(OffsetDateTime.now().minusMinutes(1));
        computer.setDeviceTokenHash(hash(deviceToken));
        computer.setLastHeartbeatAt(OffsetDateTime.now());
        when(computerRepository.findForUpdateByDeviceTokenHash(hash(deviceToken)))
                .thenReturn(Optional.of(computer));
        when(computerRepository.save(any(AssessmentComputer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(leaseRepository.findActiveForComputer(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)).thenReturn(Optional.empty());

        TenantContext.setOrganizationId(organizationId);
        assertThat(service.heartbeat(deviceToken).computerId()).isEqualTo(computerId);

        TenantContext.setOrganizationId(UUID.randomUUID());

        assertThatThrownBy(() -> service.heartbeat(deviceToken))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void rejectsCandidateCredentialBoundToAnotherSession() {
        computer.setDeviceTokenHash(hash(deviceToken));
        lease.setStatus(AssessmentDeviceLeaseStatus.IN_USE);
        lease.setCandidateTokenHash(hash("candidate-secret"));
        lease.setCandidateTokenExpiresAt(OffsetDateTime.now().plusMinutes(30));
        when(computerRepository.findByDeviceTokenHash(hash(deviceToken))).thenReturn(Optional.of(computer));
        when(leaseRepository.findFirstByComputerIdAndStatusNotOrderByAssignedAtDesc(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)).thenReturn(Optional.of(lease));

        assertThatThrownBy(() -> service.requireCandidateAccess(
                "candidate-secret", deviceToken, UUID.randomUUID()))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void candidateAccessRequiresBothValidUnexpiredCredentialsFromTheCurrentTenant() {
        String candidateToken = "candidate-secret";
        computer.setDeviceTokenHash(hash(deviceToken));
        lease.setStatus(AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED);
        lease.setCandidateTokenHash(hash(candidateToken));
        lease.setCandidateTokenExpiresAt(OffsetDateTime.now().plusMinutes(20));
        when(computerRepository.findByDeviceTokenHash(hash(deviceToken))).thenReturn(Optional.of(computer));
        when(leaseRepository.findFirstByComputerIdAndStatusNotOrderByAssignedAtDesc(
                computerId, AssessmentDeviceLeaseStatus.RELEASED)).thenReturn(Optional.of(lease));
        TenantContext.setOrganizationId(organizationId);

        assertThat(service.requireCandidateAccess(candidateToken, deviceToken)).isSameAs(lease);

        TenantContext.setOrganizationId(UUID.randomUUID());
        assertThatThrownBy(() -> service.requireCandidateAccess(candidateToken, deviceToken))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));

        TenantContext.setOrganizationId(organizationId);
        assertThatThrownBy(() -> service.requireCandidateAccess("wrong-candidate-token", deviceToken))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));

        lease.setCandidateTokenExpiresAt(OffsetDateTime.now().minusSeconds(1));
        assertThatThrownBy(() -> service.requireCandidateAccess(candidateToken, deviceToken))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception ->
                        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void secureReleaseRequiresScopedNonceAndLeavesDeviceUnavailableWithoutConfirmation() {
        UUID attemptId = UUID.randomUUID();
        TenantContext.setOrganizationId(organizationId);
        lease.setId(UUID.randomUUID());
        lease.setOrganizationId(organizationId);
        lease.setBranchId(branchId);
        lease.setStatus(AssessmentDeviceLeaseStatus.SUBMITTED_PENDING_RELEASE);
        lease.setSubmissionReference(attemptId);
        lease.setSubmissionConfirmedAt(OffsetDateTime.now());

        when(computerRepository.findForUpdateByDeviceTokenHash(anyString()))
                .thenReturn(Optional.of(computer));
        when(leaseRepository.findActiveForComputer(computerId, AssessmentDeviceLeaseStatus.RELEASED))
                .thenReturn(Optional.of(lease));

        var prepared = service.prepareSecureRelease(deviceToken, "stale-candidate-cookie");

        assertThat(prepared.attemptId()).isEqualTo(attemptId);
        assertThat(prepared.cleanupNonce()).isNotBlank();
        assertThat(lease.getStatus()).isEqualTo(AssessmentDeviceLeaseStatus.SUBMITTED_PENDING_RELEASE);

        when(leaseRepository.findCleanupLeaseForUpdate(
                eq(computerId),
                eq(attemptId),
                any(java.util.List.class))).thenReturn(Optional.of(lease));
        assertThatThrownBy(() -> service.confirmSecureRelease(
                deviceToken, "candidate-cookie", "wrong-nonce", attemptId))
                .isInstanceOf(com.empuci.school_mgt_system.common.exception.ConflictException.class);
        assertThat(lease.getStatus()).isEqualTo(AssessmentDeviceLeaseStatus.SUBMITTED_PENDING_RELEASE);
    }

    @Test
    void secureReleaseIsIdempotentForTheSameVerifiedNonce() {
        UUID attemptId = UUID.randomUUID();
        TenantContext.setOrganizationId(organizationId);
        lease.setId(UUID.randomUUID());
        lease.setOrganizationId(organizationId);
        lease.setBranchId(branchId);
        lease.setStatus(AssessmentDeviceLeaseStatus.SUBMITTED_PENDING_RELEASE);
        lease.setSubmissionReference(attemptId);
        lease.setSubmissionConfirmedAt(OffsetDateTime.now());

        when(computerRepository.findForUpdateByDeviceTokenHash(anyString()))
                .thenReturn(Optional.of(computer));
        when(leaseRepository.findActiveForComputer(computerId, AssessmentDeviceLeaseStatus.RELEASED))
                .thenReturn(Optional.of(lease));
        var prepared = service.prepareSecureRelease(deviceToken, null);
        when(leaseRepository.findCleanupLeaseForUpdate(
                eq(computerId), eq(attemptId), any(java.util.List.class)))
                .thenReturn(Optional.of(lease));

        var first = service.confirmSecureRelease(
                deviceToken, null, prepared.cleanupNonce(), attemptId);
        assertThat(first.status()).isEqualTo("AVAILABLE");
        assertThat(lease.getStatus()).isEqualTo(AssessmentDeviceLeaseStatus.RELEASED);
        assertThat(lease.getCleanupCompletedAt()).isNotNull();

        var second = service.confirmSecureRelease(
                deviceToken, null, prepared.cleanupNonce(), attemptId);
        assertThat(second.status()).isEqualTo("AVAILABLE");
        verify(leaseRepository, times(2)).findCleanupLeaseForUpdate(
                eq(computerId), eq(attemptId), eq(java.util.List.of(
                        AssessmentDeviceLeaseStatus.SUBMITTED_PENDING_RELEASE,
                        AssessmentDeviceLeaseStatus.RELEASED)));
    }

    @Test
    void dashboardIncludesAttemptStateAndDoesNotReleaseSubmittedComputer() {
        User actor = User.builder().id(UUID.randomUUID()).isActive(true).isArchived(false).build();
        Venue venue = computer.getVenue();
        venue.setId(UUID.randomUUID());
        venue.setName("Exam Hall");
        computer.setCode("LAB-01");
        computer.setDisplayName("Lab computer 1");
        computer.setSeatLabel("A1");
        computer.setEnrolledAt(OffsetDateTime.now().minusMinutes(1));
        computer.setDeviceTokenHash("hashed-device-token");
        computer.setLastHeartbeatAt(OffsetDateTime.now());
        session.setVenue(venue);
        session.getVersion().setStatus(AssessmentVersionStatus.PUBLISHED);
        session.getVersion().getAssessment().setOrganization(computer.getOrganization());
        session.getVersion().getAssessment().setName("Final examination");
        session.getVersion().getAssessment().setIsActive(true);

        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setCandidate(lease.getCandidate());
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        lease.setStatus(AssessmentDeviceLeaseStatus.SUBMITTED_PENDING_RELEASE);

        when(access.currentActor()).thenReturn(actor);
        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(sessionRepository.findDetailedById(sessionId)).thenReturn(Optional.of(session));
        when(invigilatorAccess.requireAssignedSession(assessmentId, sessionId, actor))
                .thenReturn(session);
        when(computerRepository.findByOrganizationIdAndBranchIdAndVenueIdOrderByCodeAsc(
                organizationId, branchId, venue.getId())).thenReturn(java.util.List.of(computer));
        when(leaseRepository.findByComputerIdInAndStatusNot(
                java.util.List.of(computerId), AssessmentDeviceLeaseStatus.RELEASED))
                .thenReturn(java.util.List.of(lease));
        when(attemptRepository.findBySessionIdAndCandidateIdInOrderByAttemptNumberDesc(
                sessionId, java.util.List.of(candidateId))).thenReturn(java.util.List.of(attempt));

        var row = service.sessionComputerStatus(assessmentId, sessionId).getFirst();

        assertThat(row.liveStatus()).isEqualTo("SUBMITTED_PENDING_RELEASE");
        assertThat(row.attemptStatus()).isEqualTo(AssessmentAttemptStatus.SUBMITTED);
        assertThat(row.available()).isFalse();
    }

    @Test
    void expiredHeartbeatShowsDisconnectedWithoutReleasingTheCandidateLease() {
        User actor = User.builder().id(UUID.randomUUID()).isActive(true).isArchived(false).build();
        Venue venue = computer.getVenue();
        venue.setId(UUID.randomUUID());
        venue.setName("Exam Hall");
        computer.setCode("LAB-01");
        computer.setDisplayName("Lab computer 1");
        computer.setSeatLabel("A1");
        computer.setEnrolledAt(OffsetDateTime.now().minusMinutes(1));
        computer.setDeviceTokenHash("hashed-device-token");
        computer.setLastHeartbeatAt(OffsetDateTime.now().minusMinutes(2));
        session.setVenue(venue);
        session.getVersion().setStatus(AssessmentVersionStatus.PUBLISHED);
        session.getVersion().getAssessment().setOrganization(computer.getOrganization());
        session.getVersion().getAssessment().setName("Final examination");
        session.getVersion().getAssessment().setIsActive(true);
        lease.setStatus(AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED);

        when(access.currentActor()).thenReturn(actor);
        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(invigilatorAccess.requireAssignedSession(assessmentId, sessionId, actor))
                .thenReturn(session);
        when(computerRepository.findByOrganizationIdAndBranchIdAndVenueIdOrderByCodeAsc(
                organizationId, branchId, venue.getId())).thenReturn(java.util.List.of(computer));
        when(leaseRepository.findByComputerIdInAndStatusNot(
                java.util.List.of(computerId), AssessmentDeviceLeaseStatus.RELEASED))
                .thenReturn(java.util.List.of(lease));

        var row = service.sessionComputerStatus(assessmentId, sessionId).getFirst();

        assertThat(row.liveStatus()).isEqualTo("DISCONNECTED");
        assertThat(row.leaseStatus()).isEqualTo(AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED);
        verify(leaseRepository, org.mockito.Mockito.never()).save(any(AssessmentDeviceLease.class));
    }

    @Test
    void preventsRegisteringComputersBeyondVenueCapacity() {
        UUID venueId = UUID.randomUUID();
        Venue venue = new Venue();
        venue.setId(venueId);
        venue.setOrganization(computer.getOrganization());
        venue.setBranch(computer.getBranch());
        venue.setIsActive(true);
        venue.setIsExamVenue(true);
        venue.setCapacity(1);
        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(access.currentActor()).thenReturn(new User());
        when(access.venue(venueId)).thenReturn(venue);
        when(computerRepository.countByVenueId(venueId)).thenReturn(1L);

        assertThatThrownBy(() -> service.createComputer(
                new AssessmentComputerCreateRequest(venueId, "LAB-02", "Lab computer 2", "A-02")))
                .isInstanceOf(com.empuci.school_mgt_system.common.exception.ConflictException.class)
                .hasMessageContaining("registered computer capacity");
    }

    private String hash(String secret) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
