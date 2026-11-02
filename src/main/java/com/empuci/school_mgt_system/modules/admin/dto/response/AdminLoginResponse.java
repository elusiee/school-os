package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.util.List;
import java.util.UUID;

public record AdminLoginResponse(
        String accessToken,
        String refreshToken,
        AuthenticatedUser user
) {

    public record AuthenticatedUser(
            UUID id,
            String email,
            String firstName,
            String lastName,
            List<AuthorizationAssignment> assignments
    ) {
    }
}
