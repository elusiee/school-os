package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.gate.entity.PickupAuthorization;
import com.empuci.school_mgt_system.modules.gate.entity.PickupCredential;
import com.empuci.school_mgt_system.modules.gate.enums.PickupAuthorizationStatus;
import com.empuci.school_mgt_system.modules.gate.enums.PickupCredentialStatus;
import com.empuci.school_mgt_system.modules.gate.enums.PickupCredentialType;
import com.empuci.school_mgt_system.modules.gate.repository.GateEventRepository;
import com.empuci.school_mgt_system.modules.gate.repository.PickupAuthorizationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.PickupCredentialRepository;
import com.empuci.school_mgt_system.modules.gate.repository.PickupReleaseRecordRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ParentGateServiceCredentialTest {

    private final ParentPortalAccessService parentAccess = mock(ParentPortalAccessService.class);
    private final StudentProfileRepository studentRepository = mock(StudentProfileRepository.class);
    private final PickupCredentialRepository credentialRepository = mock(PickupCredentialRepository.class);
    private final PickupCredentialSecretCipher cipher =
            new PickupCredentialSecretCipher("test-pickup-credential-hmac-key-material-32-bytes");
    private final ParentGateService service = new ParentGateService(
            parentAccess,
            studentRepository,
            mock(GateEventRepository.class),
            mock(PickupAuthorizationRepository.class),
            credentialRepository,
            mock(PickupReleaseRecordRepository.class),
            mock(AssetService.class),
            cipher);

    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID parentId = UUID.randomUUID();
    private final UUID authorizationId = UUID.randomUUID();

    @BeforeEach
    void setTenantAndLinkedStudent() {
        TenantContext.setOrganizationId(organizationId);
        Branch branch = mock(Branch.class);
        when(branch.getId()).thenReturn(branchId);
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .branch(branch)
                .isArchived(false)
                .build();
        when(studentRepository.findByIdAndOrganizationId(studentId, organizationId)).thenReturn(Optional.of(student));
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    @Test
    void parentCanRetrieveOnlyTheLinkedChildsStillUsableCredential() {
        Branch branch = mock(Branch.class);
        when(branch.getId()).thenReturn(branchId);
        Organization organization = mock(Organization.class);
        when(organization.getId()).thenReturn(organizationId);
        PickupAuthorization authorization = PickupAuthorization.builder()
                .id(authorizationId)
                .branch(branch)
                .authorizationStatus(PickupAuthorizationStatus.ACTIVE)
                .build();
        PickupCredential credential = PickupCredential.builder()
                .organization(organization)
                .authorization(authorization)
                .credentialId("AB12CD")
                .expiresAt(Instant.now().plusSeconds(600))
                .status(PickupCredentialStatus.ACTIVE)
                .build();
        String aad = PickupCredentialSecretCipher.associatedData(
                organizationId, branchId, authorizationId, credential.getCredentialId());
        credential.setEncryptedSecret(cipher.encrypt("004271", aad));
        when(credentialRepository.findRecoverableForParent(
                eq(authorizationId), eq(organizationId), eq(branchId), eq(parentId), eq(studentId),
                eq(PickupAuthorizationStatus.ACTIVE), eq(PickupCredentialStatus.ACTIVE),
                eq(PickupCredentialType.PICKUP_QR), any(Instant.class),
                eq(GatePickupService.MAX_FAILED_ATTEMPTS)))
                .thenReturn(Optional.of(credential));

        var response = service.credential(studentId, authorizationId, parentId);

        assertThat(response.credentialCode()).isEqualTo("AB12CD");
        assertThat(response.credentialSecret()).isEqualTo("004271");
        verify(parentAccess).requireChildAccess(parentId, organizationId, studentId);
    }

    @Test
    void linkedParentCannotRetrieveUsedExpiredOrLegacyHashOnlyCredential() {
        when(credentialRepository.findRecoverableForParent(
                eq(authorizationId), eq(organizationId), eq(branchId), eq(parentId), eq(studentId),
                eq(PickupAuthorizationStatus.ACTIVE), eq(PickupCredentialStatus.ACTIVE),
                eq(PickupCredentialType.PICKUP_QR), any(Instant.class),
                eq(GatePickupService.MAX_FAILED_ATTEMPTS)))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.credential(studentId, authorizationId, parentId))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void unlinkedParentCannotReachCredentialLookup() {
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
                .when(parentAccess).requireChildAccess(parentId, organizationId, studentId);

        assertThatThrownBy(() -> service.credential(studentId, authorizationId, parentId))
                .isInstanceOf(ResponseStatusException.class);

        verifyNoInteractions(credentialRepository);
    }
}
