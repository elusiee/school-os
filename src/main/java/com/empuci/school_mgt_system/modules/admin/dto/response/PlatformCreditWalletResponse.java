package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PlatformCreditWalletResponse(
        UUID organizationId,
        int balance,
        OffsetDateTime updatedAt
) {}
