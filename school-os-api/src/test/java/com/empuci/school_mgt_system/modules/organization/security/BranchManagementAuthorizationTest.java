package com.empuci.school_mgt_system.modules.organization.security;

import com.empuci.school_mgt_system.security.AuthorizationEvaluator;
import com.empuci.school_mgt_system.security.BranchContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BranchManagementAuthorizationTest {
    @Mock private AuthorizationEvaluator authorizationEvaluator;
    @InjectMocks private BranchManagementAuthorization authorization;

    @AfterEach
    void clearBranchContext() {
        BranchContext.clear();
    }

    @Test
    void branchPermissionOnlyManagesTheActiveBranch() {
        Authentication authentication = mock(Authentication.class);
        UUID activeBranchId = UUID.randomUUID();
        UUID otherBranchId = UUID.randomUUID();
        BranchContext.setBranchId(activeBranchId);
        when(authorizationEvaluator.hasOrganizationPermission(authentication, "BRANCH_UPDATE"))
                .thenReturn(false);
        when(authorizationEvaluator.hasPermission(authentication, "BRANCH_UPDATE")).thenReturn(true);

        assertThat(authorization.canManageBranch(authentication, "BRANCH_UPDATE", activeBranchId)).isTrue();
        assertThat(authorization.canManageBranch(authentication, "BRANCH_UPDATE", otherBranchId)).isFalse();
    }

    @Test
    void organizationPermissionCanManageAnyBranchWithoutActiveBranch() {
        Authentication authentication = mock(Authentication.class);
        UUID branchId = UUID.randomUUID();
        when(authorizationEvaluator.hasOrganizationPermission(authentication, "BRANCH_DELETE"))
                .thenReturn(true);

        assertThat(authorization.canManageBranch(authentication, "BRANCH_DELETE", branchId)).isTrue();
        verify(authorizationEvaluator, never()).hasPermission(authentication, "BRANCH_DELETE");
    }
}
