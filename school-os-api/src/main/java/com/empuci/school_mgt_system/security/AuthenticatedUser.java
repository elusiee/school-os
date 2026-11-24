package com.empuci.school_mgt_system.security;

import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        UUID organizationId,
        String email
) {
}