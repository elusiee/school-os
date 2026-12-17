package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorSecretCipher;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardIssueResponse;
import com.empuci.school_mgt_system.modules.gate.entity.StudentIdCard;
import com.empuci.school_mgt_system.modules.gate.repository.GateConfigurationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateEventRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentIdCardRepository;
import com.empuci.school_mgt_system.modules.grading.repository.ReportCardBranchSignatoryRepository;
import com.empuci.school_mgt_system.modules.grading.repository.ReportCardUserSignatureRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.repository.OrganizationBrandingRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class StudentIdCardServiceTest {
    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final StudentIdCardRepository cards = mock(StudentIdCardRepository.class);
    private final StudentProfileRepository students = mock(StudentProfileRepository.class);
    private final GateEventRepository gateEvents = mock(GateEventRepository.class);
    private final GateConfigurationRepository gateConfigurations = mock(GateConfigurationRepository.class);
    private final BranchRepository branches = mock(BranchRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final OrganizationBrandingRepository branding = mock(OrganizationBrandingRepository.class);
    private final SecurityContextHelper security = mock(SecurityContextHelper.class);
    private final AuditService audit = mock(AuditService.class);
    private final TwoFactorSecretCipher tokenCipher = mock(TwoFactorSecretCipher.class);
    private final ReportCardBranchSignatoryRepository branchSignatories = mock(ReportCardBranchSignatoryRepository.class);
    private final ReportCardUserSignatureRepository userSignatures = mock(ReportCardUserSignatureRepository.class);
    private final AssetRepository assets = mock(AssetRepository.class);
    private final AssetService assetService = mock(AssetService.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final StudentIdCardService service = new StudentIdCardService(
            cards, students, gateEvents, gateConfigurations, branches, users, branding, security, audit,
            tokenCipher, branchSignatories, userSignatures, assets, assetService, authorizationService);
    private final Organization organization = Organization.builder().id(organizationId).name("North School").build();
    private final Branch branch = Branch.builder().id(branchId).name("Main Campus").organization(organization).build();

    @BeforeEach
    void setContext() {
        TenantContext.setOrganizationId(organizationId);
        BranchContext.setBranchId(branchId);
        when(branches.findByIdAndOrganizationId(branchId, organizationId)).thenReturn(Optional.of(branch));
        when(security.getAuthenticatedUserId()).thenReturn(actorId);
        when(authorizationService.hasPermission(actorId, organizationId, branchId, "STUDENT_UPDATE"))
                .thenReturn(true);
        when(authorizationService.hasResourceAccess(
                actorId, organizationId, branchId, "STUDENT_UPDATE", ResourceType.STUDENT, studentId))
                .thenReturn(true);
        when(authorizationService.hasPermission(actorId, organizationId, branchId, "STUDENT_VIEW"))
                .thenReturn(true);
        when(authorizationService.hasResourceAccess(
                actorId, organizationId, branchId, "STUDENT_VIEW", ResourceType.STUDENT, studentId))
                .thenReturn(true);
        when(users.findByIdAndOrganization_Id(actorId, organizationId))
                .thenReturn(Optional.of(User.builder().id(actorId).organization(organization).build()));
        when(branding.findById(organizationId)).thenReturn(Optional.empty());
        when(tokenCipher.hasPersistentKeyConfigured()).thenReturn(true);
        when(tokenCipher.encrypt(anyString(), anyString())).thenAnswer(invocation -> "encrypted:" + invocation.getArgument(0));
    }

    @AfterEach
    void clearContext() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void issueReturnsOpaqueQrTokenAndPersistsDigestAndEncryptedToken() {
        StudentProfile student = activeStudent();
        when(students.findForGateMovement(studentId, branchId, organizationId)).thenReturn(Optional.of(student));
        when(cards.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdAndRevokedAtIsNull(
                organizationId, branchId, studentId)).thenReturn(Optional.empty());
        when(cards.countByOrganizationIdAndBranchIdAndStudentProfileId(organizationId, branchId, studentId)).thenReturn(0L);
        when(cards.saveAndFlush(any(StudentIdCard.class))).thenAnswer(invocation -> invocation.getArgument(0));

        StudentIdCardIssueResponse response = service.issue(studentId);

        assertThat(response.token()).matches("^[A-Za-z0-9_-]{43}$");
        assertThat(response.cardVersion()).isEqualTo(1);
        assertThat(response.studentName()).isEqualTo("Ada Lovelace");
        assertThat(response.config().layout()).isEqualTo("CLASSIC");
        verify(cards).saveAndFlush(argThat(card -> card.getTokenHash().equals(sha256(response.token()))
                && card.getEncryptedToken().equals("encrypted:" + response.token())
                && !card.getTokenHash().equals(response.token())
                && card.getCardVersion() == 1));
        verify(audit).record(any(User.class), eq(branchId), eq("STUDENT_ID_CARD_ISSUED"),
                eq("STUDENT_ID_CARD"), any(UUID.class), contains("cardVersion=1"));
    }

    @Test
    void issueReplacesPriorCredentialAndIncrementsVersion() {
        StudentProfile student = activeStudent();
        StudentIdCard previous = StudentIdCard.builder().id(UUID.randomUUID()).cardVersion(4).build();
        when(students.findForGateMovement(studentId, branchId, organizationId)).thenReturn(Optional.of(student));
        when(cards.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdAndRevokedAtIsNull(
                organizationId, branchId, studentId)).thenReturn(Optional.of(previous));
        when(cards.countByOrganizationIdAndBranchIdAndStudentProfileId(organizationId, branchId, studentId)).thenReturn(4L);
        when(cards.saveAndFlush(any(StudentIdCard.class))).thenAnswer(invocation -> invocation.getArgument(0));

        StudentIdCardIssueResponse response = service.issue(studentId);

        assertThat(response.cardVersion()).isEqualTo(5);
        assertThat(previous.getRevokedAt()).isNotNull();
        assertThat(previous.getRevokedBy()).isEqualTo(actorId);
        verify(cards, times(2)).saveAndFlush(any(StudentIdCard.class));
    }

    @Test
    void issueDoesNotRevokeExistingCardWhenPersistentEncryptionKeyIsUnavailable() {
        when(tokenCipher.hasPersistentKeyConfigured()).thenReturn(false);
        when(students.findForGateMovement(studentId, branchId, organizationId))
                .thenReturn(Optional.of(activeStudent()));

        assertThatThrownBy(() -> service.issue(studentId))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        verify(cards, never()).findFirstByOrganizationIdAndBranchIdAndStudentProfileIdAndRevokedAtIsNull(
                organizationId, branchId, studentId);
        verify(cards, never()).save(any(StudentIdCard.class));
    }

    @Test
    void issueRejectsStudentsOutsideTheCallersResourceScope() {
        when(students.findForGateMovement(studentId, branchId, organizationId))
                .thenReturn(Optional.of(activeStudent()));
        when(authorizationService.hasResourceAccess(
                actorId, organizationId, branchId, "STUDENT_UPDATE", ResourceType.STUDENT, studentId))
                .thenReturn(false);

        assertThatThrownBy(() -> service.issue(studentId))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(cards, never()).save(any(StudentIdCard.class));
    }

    @Test
    void scanRejectsAValidCredentialWhenItIsNotIssuedForTheActiveBranch() {
        String token = "0123456789abcdef0123456789abcdef0123456789A";
        when(cards.findByOrganizationIdAndBranchIdAndTokenHashAndRevokedAtIsNull(
                organizationId, branchId, sha256(token))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.scan(token))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(cards).findByOrganizationIdAndBranchIdAndTokenHashAndRevokedAtIsNull(
                organizationId, branchId, sha256(token));
    }

    @Test
    void viewingActiveCardReturnsSameTokenAndDoesNotRotateOrRevokeIt() {
        StudentProfile student = activeStudent();
        UUID cardId = UUID.randomUUID();
        String token = "0123456789abcdef0123456789abcdef0123456789A";
        StudentIdCard card = StudentIdCard.builder()
                .id(cardId)
                .organizationId(organizationId)
                .branchId(branchId)
                .studentProfileId(studentId)
                .tokenHash(sha256(token))
                .encryptedToken("encrypted-token")
                .cardVersion(3)
                .issuedBy(actorId)
                .issuedAt(java.time.Instant.now())
                .build();
        when(students.findForGateMovement(studentId, branchId, organizationId)).thenReturn(Optional.of(student));
        when(cards.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdAndRevokedAtIsNull(
                organizationId, branchId, studentId)).thenReturn(Optional.of(card));
        when(tokenCipher.decrypt("encrypted-token",
                "student-id-card:" + organizationId + ":" + branchId + ":" + studentId + ":" + cardId))
                .thenReturn(token);

        StudentIdCardIssueResponse response = service.viewActive(studentId);

        assertThat(response.token()).isEqualTo(token);
        assertThat(response.cardVersion()).isEqualTo(3);
        assertThat(card.getRevokedAt()).isNull();
        verify(cards, never()).save(any(StudentIdCard.class));
        verify(audit).record(any(User.class), eq(branchId), eq("STUDENT_ID_CARD_VIEWED"),
                eq("STUDENT_ID_CARD"), eq(cardId), eq("cardVersion=3"));
    }

    @Test
    void viewingLegacyActiveCardWithoutEncryptedTokenExplainsItMustBeReplacedOnce() {
        when(students.findForGateMovement(studentId, branchId, organizationId))
                .thenReturn(Optional.of(activeStudent()));
        when(cards.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdAndRevokedAtIsNull(
                organizationId, branchId, studentId))
                .thenReturn(Optional.of(StudentIdCard.builder().id(UUID.randomUUID()).cardVersion(1).build()));

        assertThatThrownBy(() -> service.viewActive(studentId))
                .isInstanceOfSatisfying(ResponseStatusException.class, error -> {
                    assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(error.getReason()).contains("Replace it once");
                });
        verify(tokenCipher, never()).decrypt(anyString(), anyString());
    }

    @Test
    void viewingActiveCardRejectsStudentsOutsideTheCallersResourceScope() {
        when(students.findForGateMovement(studentId, branchId, organizationId))
                .thenReturn(Optional.of(activeStudent()));
        when(authorizationService.hasResourceAccess(
                actorId, organizationId, branchId, "STUDENT_UPDATE", ResourceType.STUDENT, studentId))
                .thenReturn(false);

        assertThatThrownBy(() -> service.viewActive(studentId))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(cards, never()).findFirstByOrganizationIdAndBranchIdAndStudentProfileIdAndRevokedAtIsNull(
                organizationId, branchId, studentId);
        verify(tokenCipher, never()).decrypt(anyString(), anyString());
    }

    private StudentProfile activeStudent() {
        return StudentProfile.builder()
                .id(studentId)
                .organization(organization)
                .branch(branch)
                .firstName("Ada")
                .lastName("Lovelace")
                .admissionNumber("ST-001")
                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                .isArchived(false)
                .build();
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.US_ASCII)));
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }
}
