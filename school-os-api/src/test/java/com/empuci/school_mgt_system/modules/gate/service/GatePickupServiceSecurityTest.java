package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupCancelRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupExceptionalReleaseRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupReleaseRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupVerifyCredentialRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.PickupAuthorizeRequest;
import com.empuci.school_mgt_system.modules.gate.entity.*;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventType;
import com.empuci.school_mgt_system.modules.gate.enums.PickupAuthorizationStatus;
import com.empuci.school_mgt_system.modules.gate.enums.PickupCredentialStatus;
import com.empuci.school_mgt_system.modules.gate.enums.PickupReleaseMethod;
import com.empuci.school_mgt_system.modules.gate.enums.PickupReleaseStatus;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyEvaluationOutcome;
import com.empuci.school_mgt_system.modules.gate.repository.*;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import org.mockito.ArgumentCaptor;

class GatePickupServiceSecurityTest {

    private final PickupAuthorizationRepository authorizationRepository = mock(PickupAuthorizationRepository.class);
    private final PickupCredentialRepository credentialRepository = mock(PickupCredentialRepository.class);
    private final AuthorizedCollectorRepository collectorRepository = mock(AuthorizedCollectorRepository.class);
    private final PickupReleaseRecordRepository releaseRepository = mock(PickupReleaseRecordRepository.class);
    private final GateConfigurationRepository configurationRepository = mock(GateConfigurationRepository.class);
    private final GateEventRepository eventRepository = mock(GateEventRepository.class);
    private final StudentProfileRepository studentRepository = mock(StudentProfileRepository.class);
    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final BranchRepository branchRepository = mock(BranchRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ParentPortalAccessService parentAccessService = mock(ParentPortalAccessService.class);
    private final AuditService auditService = mock(AuditService.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final GatePolicyEvaluator gatePolicyEvaluator = mock(GatePolicyEvaluator.class);
    private final PickupCredentialSecretHasher credentialSecretHasher =
            new PickupCredentialSecretHasher("test-pickup-credential-hmac-key-material-32-bytes");
    private final PickupCredentialSecretCipher credentialSecretCipher =
            new PickupCredentialSecretCipher("test-pickup-credential-hmac-key-material-32-bytes");
    private final GatePickupService service = new GatePickupService(
            authorizationRepository,
            credentialRepository,
            collectorRepository,
            releaseRepository,
            configurationRepository,
            eventRepository,
            studentRepository,
            organizationRepository,
            branchRepository,
            userRepository,
            parentAccessService,
            auditService,
            eventPublisher,
            credentialSecretHasher,
            credentialSecretCipher,
            gatePolicyEvaluator);

    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();

    @BeforeEach
    void setTenantAndBranchContext() {
        TenantContext.setOrganizationId(organizationId);
        BranchContext.setBranchId(branchId);
        when(branchRepository.existsByIdAndOrganizationId(branchId, organizationId)).thenReturn(true);
        when(gatePolicyEvaluator.evaluate(any(StudentProfile.class), any(Instant.class), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT,
                        true,
                        false,
                        false,
                        false,
                        java.util.List.of(),
                        "Policy allows independent departure."));
    }

    @AfterEach
    void clearTenantAndBranchContext() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void parentCannotAuthorizeAnUnlinkedChild() {
        UUID parentId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        when(parentAccessService.isParentPortalUser(parentId, organizationId)).thenReturn(true);
        doThrow(new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN))
                .when(parentAccessService).requireChildAccess(parentId, organizationId, childId);

        assertThatThrownBy(() -> service.authorize(new PickupAuthorizeRequest(
                childId, "SELF", null, null, null, null), parentId))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        verifyNoInteractions(studentRepository, authorizationRepository, credentialRepository);
    }

    @Test
    void authorizationCreatesConfiguredUppercaseCodeAndDigitSecretAndStoresOnlyItsHash() throws Exception {
        UUID parentId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        Organization organization = mock(Organization.class);
        Branch branch = mock(Branch.class);
        when(organization.getId()).thenReturn(organizationId);
        when(branch.getId()).thenReturn(branchId);
        StudentProfile student = StudentProfile.builder()
                .id(childId)
                .organization(organization)
                .branch(branch)
                .firstName("Ada")
                .lastName("Learner")
                .isArchived(false)
                .build();
        User parent = User.builder()
                .id(parentId)
                .organization(organization)
                .firstName("Grace")
                .lastName("Guardian")
                .isActive(true)
                .isArchived(false)
                .build();
        GateConfiguration configuration = GateConfiguration.builder()
                .pickupCredentialCodeLength(10)
                .pickupCredentialSecretLength(8)
                .pickupCredentialTtlMinutes(30)
                .build();

        when(parentAccessService.isParentPortalUser(parentId, organizationId)).thenReturn(true);
        when(studentRepository.findByIdAndOrganizationId(childId, organizationId)).thenReturn(Optional.of(student));
        when(branchRepository.findByIdAndOrganizationId(branchId, organizationId)).thenReturn(Optional.of(branch));
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(organization));
        when(userRepository.findById(parentId)).thenReturn(Optional.of(parent));
        when(configurationRepository.findByBranchIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(configuration));
        when(authorizationRepository.save(any(PickupAuthorization.class)))
                .thenAnswer(invocation -> {
                    PickupAuthorization authorization = invocation.getArgument(0);
                    authorization.setId(UUID.randomUUID());
                    return authorization;
                });
        when(credentialRepository.save(any(PickupCredential.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(collectorRepository.save(any(AuthorizedCollector.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.authorize(new PickupAuthorizeRequest(
                childId, "SELF", null, null, null, 1), parentId);

        assertThat(response.credentialCode()).matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{10}");
        assertThat(response.credentialSecret()).matches("[0-9]{8}");
        ArgumentCaptor<PickupCredential> savedCredential = ArgumentCaptor.forClass(PickupCredential.class);
        verify(credentialRepository).save(savedCredential.capture());
        assertThat(savedCredential.getValue().getCredentialId()).isEqualTo(response.credentialCode());
        assertThat(savedCredential.getValue().getTokenAlgorithm()).isEqualTo("HMAC-SHA256");
        assertThat(savedCredential.getValue().getTokenHash())
                .isEqualTo(credentialSecretHasher.hash(response.credentialSecret()))
                .isNotEqualTo(response.credentialSecret());
        assertThat(savedCredential.getValue().getEncryptedSecret())
                .startsWith("v1:")
                .isNotEqualTo(response.credentialSecret());
        assertThat(credentialSecretCipher.decrypt(
                savedCredential.getValue().getEncryptedSecret(),
                PickupCredentialSecretCipher.associatedData(
                        organizationId, branchId, savedCredential.getValue().getAuthorization().getId(),
                        savedCredential.getValue().getCredentialId())))
                .isEqualTo(response.credentialSecret());
        verify(credentialRepository).existsByCredentialId(response.credentialCode());
    }

    @Test
    void verificationLocksCredentialAndRevokesItAfterFiveFailedSecrets() {
        UUID authorizationId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Organization organization = mock(Organization.class);
        Branch branch = mock(Branch.class);
        StudentProfile student = mock(StudentProfile.class);
        when(organization.getId()).thenReturn(organizationId);
        when(branch.getId()).thenReturn(branchId);
        when(student.getOrganization()).thenReturn(organization);
        when(student.getBranch()).thenReturn(branch);

        PickupAuthorization authorization = PickupAuthorization.builder()
                .id(authorizationId)
                .organization(organization)
                .branch(branch)
                .studentProfile(student)
                .authorizationStatus(PickupAuthorizationStatus.ACTIVE)
                .validFrom(Instant.now().minusSeconds(10))
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        PickupCredential credential = PickupCredential.builder()
                .organization(organization)
                .authorization(authorization)
                .credentialId("GC-TEST")
                .tokenHash("0".repeat(64))
                .status(PickupCredentialStatus.ACTIVE)
                .expiresAt(Instant.now().plusSeconds(600))
                .attempts(0)
                .build();
        when(credentialRepository.findForUpdate("GC-TEST", organizationId, branchId))
                .thenReturn(Optional.of(credential));
        when(authorizationRepository.findForUpdate(authorizationId, organizationId, branchId))
                .thenReturn(Optional.of(authorization));
        when(credentialRepository.save(any(PickupCredential.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        for (int attempt = 0; attempt < 5; attempt++) {
            assertThat(service.verify(new PickupVerifyCredentialRequest("GC-TEST", "wrong-secret"), actorId).status())
                    .isEqualTo("INVALID");
        }

        assertThat(credential.getAttempts()).isEqualTo(5);
        assertThat(credential.getStatus()).isEqualTo(PickupCredentialStatus.REVOKED);
        verify(credentialRepository, times(5)).findForUpdate("GC-TEST", organizationId, branchId);
        verify(authorizationRepository, times(5)).findForUpdate(authorizationId, organizationId, branchId);
    }

    @Test
    void unknownCredentialReturnsSameGenericInvalidStatusAndIsTenantBranchScoped() {
        when(credentialRepository.findForUpdate("GC-UNKNOWN", organizationId, branchId))
                .thenReturn(Optional.empty());

        var response = service.verify(new PickupVerifyCredentialRequest("GC-UNKNOWN", "guess"), UUID.randomUUID());

        assertThat(response.status()).isEqualTo("INVALID");
        assertThat(response.credentialId()).isNull();
        verify(credentialRepository).findForUpdate("GC-UNKNOWN", organizationId, branchId);
        verifyNoInteractions(authorizationRepository);
    }

    @Test
    void verificationReturnsCollectorContextAndSecretGatedLifecycleStatuses() throws Exception {
        UUID authorizationId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        UUID parentId = UUID.randomUUID();
        UUID collectorId = UUID.randomUUID();
        String secret = "one-time-secret";
        Instant now = Instant.now();
        Organization organization = mock(Organization.class);
        Branch branch = mock(Branch.class);
        when(organization.getId()).thenReturn(organizationId);
        when(branch.getId()).thenReturn(branchId);
        StudentProfile student = StudentProfile.builder()
                .id(childId)
                .organization(organization)
                .branch(branch)
                .firstName("Ada")
                .lastName("Lovelace")
                .isArchived(false)
                .build();
        User parent = User.builder().id(parentId).organization(organization).build();
        PickupAuthorization authorization = PickupAuthorization.builder()
                .id(authorizationId)
                .organization(organization)
                .branch(branch)
                .studentProfile(student)
                .parentUser(parent)
                .authorizationStatus(PickupAuthorizationStatus.ACTIVE)
                .validFrom(now.minusSeconds(30))
                .expiresAt(now.plusSeconds(1800))
                .build();
        PickupCredential credential = PickupCredential.builder()
                .organization(organization)
                .authorization(authorization)
                .credentialType(com.empuci.school_mgt_system.modules.gate.enums.PickupCredentialType.PICKUP_QR)
                .credentialId("GC-VERIFIED")
                .tokenAlgorithm("SHA256")
                .tokenHash(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                        .digest(secret.getBytes(StandardCharsets.UTF_8))))
                .status(PickupCredentialStatus.ACTIVE)
                .expiresAt(now.plusSeconds(900))
                .build();
        AuthorizedCollector collector = AuthorizedCollector.builder()
                .id(collectorId)
                .authorization(authorization)
                .organization(organization)
                .branch(branch)
                .studentProfile(student)
                .parentUser(parent)
                .collectorName("Authorized Collector")
                .collectorRelationship("Aunt")
                .isActive(true)
                .validFrom(now.minusSeconds(30))
                .expiresAt(now.plusSeconds(900))
                .build();
        when(credentialRepository.findForUpdate("GC-VERIFIED", organizationId, branchId))
                .thenReturn(Optional.of(credential));
        when(authorizationRepository.findForUpdate(authorizationId, organizationId, branchId))
                .thenReturn(Optional.of(authorization));
        when(credentialRepository.save(any(PickupCredential.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(collectorRepository
                .findFirstByAuthorization_IdAndOrganizationIdAndBranchIdAndStudentProfileIdAndParentUserIdAndIsActiveTrue(
                        authorizationId, organizationId, branchId, childId, parentId))
                .thenReturn(Optional.of(collector));

        var verified = service.verify(new PickupVerifyCredentialRequest("GC-VERIFIED", secret), UUID.randomUUID());
        assertThat(verified.status()).isEqualTo("VALID");
        assertThat(verified.authorizationId()).isEqualTo(authorizationId);
        assertThat(verified.authorizedCollectorId()).isEqualTo(collectorId);

        authorization.setAuthorizationStatus(PickupAuthorizationStatus.CANCELLED);
        assertThat(service.verify(new PickupVerifyCredentialRequest("GC-VERIFIED", secret), UUID.randomUUID()).status())
                .isEqualTo("CANCELLED");
        assertThat(service.verify(new PickupVerifyCredentialRequest("GC-VERIFIED", "wrong-secret"), UUID.randomUUID()).status())
                .isEqualTo("INVALID");

        authorization.setAuthorizationStatus(PickupAuthorizationStatus.ACTIVE);
        credential.setStatus(PickupCredentialStatus.CONSUMED);
        credential.setUsedAt(Instant.now());
        assertThat(service.verify(new PickupVerifyCredentialRequest("GC-VERIFIED", secret), UUID.randomUUID()).status())
                .isEqualTo("ALREADY_USED");
    }

    @Test
    void releaseConsumesCredentialAndRejectsReplay() throws Exception {
        UUID authorizationId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        UUID parentId = UUID.randomUUID();
        UUID staffId = UUID.randomUUID();
        UUID collectorId = UUID.randomUUID();
        Organization organization = mock(Organization.class);
        Branch branch = mock(Branch.class);
        when(organization.getId()).thenReturn(organizationId);
        when(branch.getId()).thenReturn(branchId);
        StudentProfile student = StudentProfile.builder()
                .id(childId)
                .organization(organization)
                .branch(branch)
                .isArchived(false)
                .build();
        User parent = User.builder().id(parentId).organization(organization).build();
        User staff = User.builder().id(staffId).organization(organization).isActive(true).build();
        Instant now = Instant.now();
        PickupAuthorization authorization = PickupAuthorization.builder()
                .id(authorizationId)
                .organization(organization)
                .branch(branch)
                .studentProfile(student)
                .parentUser(parent)
                .authorizationStatus(PickupAuthorizationStatus.ACTIVE)
                .validFrom(now.minusSeconds(60))
                .expiresAt(now.plusSeconds(3600))
                .build();
        String secret = "valid-pickup-secret";
        String tokenHash = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8)));
        PickupCredential credential = PickupCredential.builder()
                .organization(organization)
                .authorization(authorization)
                .credentialId("GC-VALID")
                .tokenAlgorithm("SHA256")
                .tokenHash(tokenHash)
                .status(PickupCredentialStatus.ACTIVE)
                .expiresAt(now.plusSeconds(600))
                .attempts(0)
                .build();
        AuthorizedCollector collector = AuthorizedCollector.builder()
                .id(collectorId)
                .organization(organization)
                .branch(branch)
                .parentUser(parent)
                .studentProfile(student)
                .authorization(authorization)
                .collectorName("Authorized Collector")
                .collectorRelationship("AUNT")
                .isActive(true)
                .validFrom(now.minusSeconds(60))
                .expiresAt(now.plusSeconds(3600))
                .build();
        when(credentialRepository.findForUpdate("GC-VALID", organizationId, branchId))
                .thenReturn(Optional.of(credential));
        when(authorizationRepository.findForUpdate(authorizationId, organizationId, branchId))
                .thenReturn(Optional.of(authorization));
        when(collectorRepository
                .findByIdAndOrganizationIdAndBranchIdAndStudentProfileIdAndAuthorizationIdAndParentUserIdAndIsActiveTrue(
                        collectorId, organizationId, branchId, childId, authorizationId, parentId))
                .thenReturn(Optional.of(collector));
        when(studentRepository.findForGateMovement(childId, branchId, organizationId))
                .thenReturn(Optional.of(student));
        when(releaseRepository.existsByAuthorization_IdAndStatus(
                authorizationId, PickupReleaseStatus.COMPLETED))
                .thenReturn(false, true);
        when(eventRepository.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDesc(
                organizationId, branchId, childId))
                .thenReturn(Optional.of(GateEvent.builder().eventType(GateEventType.ARRIVAL).build()));
        when(userRepository.findById(staffId)).thenReturn(Optional.of(staff));
        when(eventRepository.save(any(GateEvent.class))).thenAnswer(invocation -> {
            GateEvent event = invocation.getArgument(0);
            event.setId(UUID.randomUUID());
            return event;
        });
        when(releaseRepository.save(any(PickupReleaseRecord.class))).thenAnswer(invocation -> {
            PickupReleaseRecord record = invocation.getArgument(0);
            record.setId(UUID.randomUUID());
            return record;
        });
        when(credentialRepository.save(any(PickupCredential.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(authorizationRepository.save(any(PickupAuthorization.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        PickupReleaseRequest request = new PickupReleaseRequest(
                "GC-VALID", secret, "PICKUP_QR", collectorId,
                "Authorized Collector", "VISUAL_ID_CHECK", null);

        assertThat(service.release(request, staffId, branchId).status()).isEqualTo("COMPLETED");
        assertThat(credential.getStatus()).isEqualTo(PickupCredentialStatus.CONSUMED);
        assertThat(authorization.getAuthorizationStatus()).isEqualTo(PickupAuthorizationStatus.COMPLETED);
        assertThatThrownBy(() -> service.release(request, staffId, branchId))
                .isInstanceOf(PickupCredentialInvalidException.class);
    }

    @Test
    void exceptionalReleaseRecordsDistinctEventAndCompletesAuthorization() {
        when(gatePolicyEvaluator.evaluate(any(StudentProfile.class), any(Instant.class), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                                GatePolicyEvaluationOutcome.BLOCK_RESTRICTION,
                                false,
                                false,
                                true,
                                false,
                                java.util.List.of(),
                                "Restriction blocks ordinary release.",
                                false),
                        new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.BLOCK_RESTRICTION,
                        false,
                        false,
                        true,
                        false,
                        java.util.List.of(),
                        "Restriction blocks ordinary release.",
                        true));
        UUID authorizationId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        UUID parentId = UUID.randomUUID();
        UUID staffId = UUID.randomUUID();
        UUID collectorId = UUID.randomUUID();
        Organization organization = mock(Organization.class);
        Branch branch = mock(Branch.class);
        when(organization.getId()).thenReturn(organizationId);
        when(branch.getId()).thenReturn(branchId);
        StudentProfile student = StudentProfile.builder()
                .id(childId)
                .organization(organization)
                .branch(branch)
                .isArchived(false)
                .build();
        User parent = User.builder().id(parentId).organization(organization).build();
        User staff = User.builder().id(staffId).organization(organization).isActive(true).build();
        Instant now = Instant.now();
        PickupAuthorization authorization = PickupAuthorization.builder()
                .id(authorizationId)
                .organization(organization)
                .branch(branch)
                .studentProfile(student)
                .parentUser(parent)
                .authorizationStatus(PickupAuthorizationStatus.ACTIVE)
                .validFrom(now.minusSeconds(30))
                .expiresAt(now.plusSeconds(1800))
                .build();
        AuthorizedCollector collector = AuthorizedCollector.builder()
                .id(collectorId)
                .organization(organization)
                .branch(branch)
                .parentUser(parent)
                .studentProfile(student)
                .authorization(authorization)
                .collectorName("Authorized Collector")
                .isActive(true)
                .validFrom(now.minusSeconds(30))
                .expiresAt(now.plusSeconds(1800))
                .build();

        when(authorizationRepository.findForUpdate(authorizationId, organizationId, branchId))
                .thenReturn(Optional.of(authorization));
        when(studentRepository.findForGateMovement(childId, branchId, organizationId))
                .thenReturn(Optional.of(student));
        when(eventRepository.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDesc(
                organizationId, branchId, childId))
                .thenReturn(Optional.of(GateEvent.builder().eventType(GateEventType.ARRIVAL).build()));
        when(collectorRepository
                .findByIdAndOrganizationIdAndBranchIdAndStudentProfileIdAndAuthorizationIdAndParentUserIdAndIsActiveTrue(
                        collectorId, organizationId, branchId, childId, authorizationId, parentId))
                .thenReturn(Optional.of(collector));
        when(userRepository.findById(staffId)).thenReturn(Optional.of(staff));
        when(eventRepository.save(any(GateEvent.class))).thenAnswer(invocation -> {
            GateEvent event = invocation.getArgument(0);
            event.setId(UUID.randomUUID());
            return event;
        });
        when(releaseRepository.save(any(PickupReleaseRecord.class))).thenAnswer(invocation -> {
            PickupReleaseRecord record = invocation.getArgument(0);
            record.setId(UUID.randomUUID());
            return record;
        });

        PickupExceptionalReleaseRequest request = new PickupExceptionalReleaseRequest(
                authorizationId, collectorId, "Authorized Collector", "VISUAL_ID_CHECK", "Emergency");
        assertThatThrownBy(() -> service.exceptionalRelease(request, staffId, branchId))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                .hasMessageContaining("Policy evaluation audit could not be committed");
        verify(eventRepository, never()).save(any(GateEvent.class));
        verify(releaseRepository, never()).save(any(PickupReleaseRecord.class));

        var response = service.exceptionalRelease(request, staffId, branchId);

        assertThat(response.status()).isEqualTo("EXCEPTIONAL");
        assertThat(authorization.getAuthorizationStatus()).isEqualTo(PickupAuthorizationStatus.COMPLETED);
        verify(eventRepository).save(argThat(event -> event.getEventType() == GateEventType.EXCEPTIONAL_RELEASE));
        verify(releaseRepository).save(argThat(record ->
                record.getStatus() == PickupReleaseStatus.EXCEPTIONAL
                        && record.getReleaseMethod() == PickupReleaseMethod.STAFF_OVERRIDE));
    }

    @Test
    void parentCancellationRevokesCredentialAndDeactivatesCollector() {
        UUID authorizationId = UUID.randomUUID();
        UUID parentId = UUID.randomUUID();
        Organization organization = mock(Organization.class);
        Branch branch = mock(Branch.class);
        StudentProfile student = StudentProfile.builder()
                .id(UUID.randomUUID())
                .firstName("Ada")
                .lastName("Lovelace")
                .build();
        User parent = User.builder().id(parentId).organization(organization).build();
        PickupAuthorization authorization = PickupAuthorization.builder()
                .id(authorizationId)
                .organization(organization)
                .branch(branch)
                .studentProfile(student)
                .parentUser(parent)
                .authorizationStatus(PickupAuthorizationStatus.ACTIVE)
                .build();
        when(parentAccessService.isParentPortalUser(parentId, organizationId)).thenReturn(true);
        when(authorizationRepository.findParentAuthorizationForUpdate(authorizationId, organizationId, parentId))
                .thenReturn(Optional.of(authorization));

        service.cancelAuthorization(authorizationId, new PickupCancelRequest("No longer needed"), parentId);

        assertThat(authorization.getAuthorizationStatus()).isEqualTo(PickupAuthorizationStatus.CANCELLED);
        assertThat(authorization.getCancelledAt()).isNotNull();
        assertThat(authorization.getCancelledReason()).isEqualTo("No longer needed");
        verify(credentialRepository).revokeActiveForAuthorization(
                authorizationId, PickupCredentialStatus.ACTIVE, PickupCredentialStatus.REVOKED);
        verify(collectorRepository).deactivateForAuthorization(authorizationId);
        org.mockito.ArgumentCaptor<Object> event = org.mockito.ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue()).isInstanceOfSatisfying(GateNotificationEvent.class, notification -> {
            assertThat(notification.recipientUserId()).isEqualTo(parentId);
            assertThat(notification.eventType()).isEqualTo("PICKUP_AUTHORIZATION_CANCELLED");
        });
    }
}
