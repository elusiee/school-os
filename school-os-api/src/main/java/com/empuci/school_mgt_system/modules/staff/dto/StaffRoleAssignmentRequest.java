package com.empuci.school_mgt_system.modules.staff.dto;

import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import com.empuci.school_mgt_system.modules.identity.dto.request.ResourceScopeRequest;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record StaffRoleAssignmentRequest(
        @NotNull UUID roleId,
        @NotNull ScopeType scopeType,
        UUID branchId,
        List<ResourceScopeRequest> resourceScopes
) {}
