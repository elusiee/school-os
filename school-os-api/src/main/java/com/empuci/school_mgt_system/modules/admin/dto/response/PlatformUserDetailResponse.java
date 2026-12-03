package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.util.UUID;

public record PlatformUserDetailResponse(
        UUID id,
        UUID organizationId,
        String firstName,
        String lastName,
        String email,
        String phone,
        boolean isActive,
        boolean emailVerified,
        boolean twoFactorEnabled
) {}
