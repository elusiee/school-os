package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PlatformSettingResponse(
        String settingKey,
        String settingValue,
        String description,
        boolean isSensitive,
        UUID updatedByAdminId,
        String updatedByAdminEmail,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {}