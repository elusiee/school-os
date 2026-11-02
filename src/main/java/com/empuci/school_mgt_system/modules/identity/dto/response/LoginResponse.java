package com.empuci.school_mgt_system.modules.identity.dto.response;

import java.util.List;
import java.util.UUID;

public record LoginResponse(
        String accessToken,
        String refreshToken,
        AuthenticatedUser user
) {

    public record AuthenticatedUser(
            UUID id,
            String email,
            String firstName,
            String lastName,
            String otherNames,
            UUID organizationId,
            List<AuthorizationAssignment> assignments
    ) {
    }

    public record BranchRole(
            UUID branchId,
            String role
    ) {
    }
}
