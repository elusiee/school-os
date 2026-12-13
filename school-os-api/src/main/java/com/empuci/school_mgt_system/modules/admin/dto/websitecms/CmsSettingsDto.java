package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

import java.util.UUID;

public record CmsSettingsDto(
        String key,
        Object value,
        String updatedAt,
        UUID updatedBy
) {}