package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentComputerCreateRequest;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.service.StudentIdCardService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.academic.scheduling.entity.Venue;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssessmentDeviceServiceTest {

    @Mock private AssessmentComputerRepository computerRepository;
    @Mock private AssessmentDeviceLeaseRepository leaseRepository;
    @Mock private AssessmentDeviceEventRepository eventRepository;
    @Mock private AssessmentSessionRepository sessionRepository;
    @Mock private AssessmentCandidateRepository candidateRepository;
    @Mock private AssessmentCandidateCheckInRepository checkInRepository;
    @Mock private AssessmentInvigilatorRepository invigilatorRepository;
    @Mock private AssessmentAccessService assessmentAccess;
    @Mock private ScheduleAccessService access;
    @Mock private StudentIdCardService studentIdCardService;
    @Mock private AuditService audit;

    @InjectMocks private AssessmentDeviceService service;

    private final UUID computerId = UUID.randomUUID();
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
        assessment.setBranch(branch);
        AssessmentVersion version = new AssessmentVersion();
        version.setAssessment(assessment);
        session = new AssessmentSession();
        session.setId(sessionId);
        session.setVersion(version);
        session.setAssessmentDate(LocalDate.now());
        session.setEndTime(LocalTime.now().plusHours(1));

        AssessmentCandidate candidate = AssessmentCandidate.builder().id(candidateId).build();
        lease = new AssessmentDeviceLease();
        lease.setComputer(computer);
        lease.setSession(session);
        lease.setCandidate(candidate);
    }

    @Test
    void redeemsCandidateCredentialOnceAndRejectsItsReplay() {
        computer.setDeviceTokenHash(hash(deviceToken));
        lease.setStatus(AssessmentDeviceLeaseStatus.CREDENTIAL_ISSUED);
        String oneTimeCode = "candidate-code";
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
