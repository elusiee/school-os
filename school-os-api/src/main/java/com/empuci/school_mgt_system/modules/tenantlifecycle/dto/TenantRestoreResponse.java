package com.empuci.school_mgt_system.modules.tenantlifecycle.dto;

import com.empuci.school_mgt_system.modules.tenantlifecycle.service.TenantRestoreService;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record TenantRestoreResponse(
        UUID organizationId,
        String slug,
        String name,
        int tablesRestored,
        long rowsRestored,
        long filesRestored,
        Instant restoredAt,
        List<String> warnings
) {
    public static TenantRestoreResponse from(TenantRestoreService.RestoreResult result) {
        return new TenantRestoreResponse(
                result.organizationId(),
                result.slug(),
                result.name(),
                result.tablesRestored(),
                result.rowsRestored(),
                result.filesRestored(),
                result.restoredAt(),
                result.warnings());
    }
}
