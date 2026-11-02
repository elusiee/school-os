package com.empuci.school_mgt_system.modules.identity.dto.request;

import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record RoleAssignRequest(
        UUID roleId,
        ScopeType scopeType,
        UUID branchId,
        String temporaryPassword,
        List<ResourceScopeRequest> resourceScopes
) {
}