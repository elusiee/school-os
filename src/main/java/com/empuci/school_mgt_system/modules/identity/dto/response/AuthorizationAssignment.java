package com.empuci.school_mgt_system.modules.identity.dto.response;

import java.util.List;
import java.util.UUID;

public record AuthorizationAssignment(
        UUID assignmentId,
        RoleInfo role,
        ScopeInfo scope,
        List<String> permissions
) {}
