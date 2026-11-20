package com.empuci.school_mgt_system.modules.tenantlifecycle.dto;

import com.empuci.school_mgt_system.modules.tenantlifecycle.service.TenantPurgeService;

import java.time.Instant;
import java.util.UUID;

public record TenantPurgeResponse(
        UUID organizationId,
        String slug,
        String name,
        UUID archiveExportId,
        int tablesDeleted,
        long filesDeleted,
        Instant purgedAt,
        boolean alreadyPurged
) {
    public static TenantPurgeResponse from(TenantPurgeService.PurgeResult result) {
        return new TenantPurgeResponse(
                result.organizationId(),
                result.slug(),
                result.name(),
                result.archiveExportId(),
                result.tablesDeleted(),
                result.filesDeleted(),
                result.purgedAt(),
                result.alreadyPurged());
    }
}
