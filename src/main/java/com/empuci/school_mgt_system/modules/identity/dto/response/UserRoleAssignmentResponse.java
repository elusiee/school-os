package com.empuci.school_mgt_system.modules.identity.dto.response;

import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record UserRoleAssignmentResponse(
        UUID id,
        RoleInfo role,
        ScopeType scopeType,
        UUID branchId,
        String branchName,
        List<AssignmentResource> resources,
        Instant createdAt
) {
    /** One class, subject or student this assignment is limited to. `name` is null for types with no readable name. */
    public record AssignmentResource(UUID id, ResourceType resourceType, UUID resourceId, String name) {}
}