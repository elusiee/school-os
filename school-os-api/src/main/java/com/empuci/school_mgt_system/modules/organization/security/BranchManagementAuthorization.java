package com.empuci.school_mgt_system.modules.organization.security;

import com.empuci.school_mgt_system.security.AuthorizationEvaluator;
import com.empuci.school_mgt_system.security.BranchContext;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.UUID;

@Component("branchManagementAuthorization")
@RequiredArgsConstructor
public class BranchManagementAuthorization {
    private final AuthorizationEvaluator authorizationEvaluator;

    public boolean canManageBranch(Authentication authentication, String permission, UUID branchId) {
        return authorizationEvaluator.hasOrganizationPermission(authentication, permission)
                || (branchId != null
                && Objects.equals(BranchContext.getBranchId(), branchId)
                && authorizationEvaluator.hasPermission(authentication, permission));
    }
}
