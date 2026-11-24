package com.empuci.school_mgt_system.modules.identity.dto.request;

import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record RoleAssignRequest(
        @NotNull UUID roleId,
        @NotNull ScopeType scopeType,
        UUID branchId,
        @Size(min = 8, max = 72) String temporaryPassword,
        @Size(max = 200) List<@Valid ResourceScopeRequest> resourceScopes
) {
}
