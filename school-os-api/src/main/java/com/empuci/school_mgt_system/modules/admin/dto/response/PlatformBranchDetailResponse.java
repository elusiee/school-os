package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.util.UUID;

public record PlatformBranchDetailResponse(
        UUID id,
        UUID organizationId,
        String name,
        boolean isDefault,
        String address,
        String timezone
) {}
