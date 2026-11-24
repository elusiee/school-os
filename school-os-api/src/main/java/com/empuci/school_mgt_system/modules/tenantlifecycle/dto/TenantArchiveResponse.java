package com.empuci.school_mgt_system.modules.tenantlifecycle.dto;

import com.empuci.school_mgt_system.modules.admin.entity.TenantExport;
import com.empuci.school_mgt_system.modules.admin.entity.TenantTombstone;

import java.time.Instant;
import java.util.UUID;

/** A deleted school, with the archive that can bring it back. */
public record TenantArchiveResponse(
        UUID tombstoneId,
        UUID organizationId,
        String slug,
        String name,
        String requestedByKind,
        String requestedByEmail,
        String reason,
        Instant requestedAt,
        Instant purgedAt,
        Instant slugReservedUntil,
        Instant restoredAt,
        TenantExportResponse archive
) {
    public static TenantArchiveResponse from(TenantTombstone tombstone, TenantExport archive) {
        return new TenantArchiveResponse(
                tombstone.getId(),
                tombstone.getOrganizationId(),
                tombstone.getSlug(),
                tombstone.getName(),
                tombstone.getRequestedByKind(),
                tombstone.getRequestedByEmail(),
                tombstone.getReason(),
                tombstone.getRequestedAt(),
                tombstone.getPurgedAt(),
                tombstone.getSlugReservedUntil(),
                tombstone.getRestoredAt(),
                archive == null ? null : TenantExportResponse.from(archive));
    }
}
