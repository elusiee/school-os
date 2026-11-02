package com.empuci.school_mgt_system.modules.identity.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record UserResponse(
        UUID id,
        UUID organizationId,
        String email,
        String firstName,
        String lastName,
        String otherNames,
        String phone,
        String temporaryPassword,
        Boolean isActive,
        OffsetDateTime createdAt
) {
}
