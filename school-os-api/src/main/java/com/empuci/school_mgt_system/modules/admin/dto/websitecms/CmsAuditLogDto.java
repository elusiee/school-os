package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

import java.util.UUID;

public record CmsAuditLogDto(
        UUID id,
        String adminEmail,
        String action,
        String entityType,
        String entityId,
        String createdAt,
        String details
) {}