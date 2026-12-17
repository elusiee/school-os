package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AuthorizationEvaluatorBranchScopeTest {

    @Test
    void deniesRequestedBranchOutsideAuthenticatedOrganizationBeforePermissionLookup() {
        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID requestedBranchId = UUID.randomUUID();
        Authentication authentication = mock(Authentication.class);
        AuthorizationService authorizationService = mock(AuthorizationService.class);
        SecurityContextHelper securityContextHelper = mock(SecurityContextHelper.class);
        BranchRepository branchRepository = mock(BranchRepository.class);
        AuthorizationEvaluator evaluator = new AuthorizationEvaluator(
                mock(ParentStudentMappingRepository.class),
                authorizationService,
                securityContextHelper,
                branchRepository);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(securityContextHelper.getAuthenticatedUser())
                .thenReturn(new AuthenticatedUser(userId, organizationId, "user@example.test"));
        when(branchRepository.findByIdAndOrganizationId(requestedBranchId, organizationId))
                .thenReturn(Optional.empty());

        assertThat(evaluator.hasPermission(authentication, "GATE_HISTORY_VIEW", requestedBranchId)).isFalse();
        verifyNoInteractions(authorizationService);
    }

    @Test
    void checksPermissionAgainstTheExplicitOrganizationOwnedBranch() {
        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID requestedBranchId = UUID.randomUUID();
        Authentication authentication = mock(Authentication.class);
        AuthorizationService authorizationService = mock(AuthorizationService.class);
        SecurityContextHelper securityContextHelper = mock(SecurityContextHelper.class);
        BranchRepository branchRepository = mock(BranchRepository.class);
        AuthorizationEvaluator evaluator = new AuthorizationEvaluator(
                mock(ParentStudentMappingRepository.class),
                authorizationService,
                securityContextHelper,
                branchRepository);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(securityContextHelper.getAuthenticatedUser())
                .thenReturn(new AuthenticatedUser(userId, organizationId, "user@example.test"));
        when(branchRepository.findByIdAndOrganizationId(requestedBranchId, organizationId))
                .thenReturn(Optional.of(mock(Branch.class)));
        when(authorizationService.hasPermission(userId, organizationId, requestedBranchId, "GATE_HISTORY_VIEW"))
                .thenReturn(true);

        assertThat(evaluator.hasPermission(authentication, "GATE_HISTORY_VIEW", requestedBranchId)).isTrue();
        verify(authorizationService).hasPermission(userId, organizationId, requestedBranchId, "GATE_HISTORY_VIEW");
    }

    @Test
    void organizationPermissionDoesNotAcceptBranchOnlyGrant() {
        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        Authentication authentication = mock(Authentication.class);
        AuthorizationService authorizationService = mock(AuthorizationService.class);
        SecurityContextHelper securityContextHelper = mock(SecurityContextHelper.class);
        AuthorizationEvaluator evaluator = new AuthorizationEvaluator(
                mock(ParentStudentMappingRepository.class),
                authorizationService,
                securityContextHelper,
                mock(BranchRepository.class));
        when(authentication.isAuthenticated()).thenReturn(true);
        when(securityContextHelper.getAuthenticatedUser())
                .thenReturn(new AuthenticatedUser(userId, organizationId, "user@example.test"));
        when(authorizationService.hasOrganizationPermission(
                userId, organizationId, null, "ACADEMIC_SESSION_UPDATE")).thenReturn(false);

        assertThat(evaluator.hasOrganizationPermission(authentication, "ACADEMIC_SESSION_UPDATE")).isFalse();
        verify(authorizationService).hasOrganizationPermission(
                userId, organizationId, null, "ACADEMIC_SESSION_UPDATE");
        verify(authorizationService, never()).hasPermission(any(), any(), any(), any());
    }
}
