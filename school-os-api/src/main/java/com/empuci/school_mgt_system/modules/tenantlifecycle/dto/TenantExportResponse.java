package com.empuci.school_mgt_system.modules.tenantlifecycle.dto;

import com.empuci.school_mgt_system.modules.admin.entity.TenantExport;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** A safe, metadata-only view of an archive. The file itself is only served by the download endpoint. */
public record TenantExportResponse(
        UUID id,
        UUID organizationId,
        String organizationName,
        String organizationSlug,
        String kind,
        String status,
        String requestedByKind,
        String requestedByEmail,
        String fileName,
        Long sizeBytes,
        String sha256,
        Map<String, Object> tableCounts,
        String failureReason,
        Instant createdAt,
        Instant startedAt,
        Instant readyAt,
        Instant expiresAt,
        Instant downloadedAt,
        Integer downloadCount,
        boolean downloadable
) {
    public static TenantExportResponse from(TenantExport export) {
        return new TenantExportResponse(
                export.getId(),
                export.getOrganizationId(),
                export.getOrganizationName(),
                export.getOrganizationSlug(),
                export.getKind(),
                export.getStatus(),
                export.getRequestedByKind(),
                export.getRequestedByEmail(),
                export.getFileName(),
                export.getSizeBytes(),
                export.getSha256(),
                export.getTableCounts(),
                export.getFailureReason(),
                export.getCreatedAt(),
                export.getStartedAt(),
                export.getReadyAt(),
                export.getExpiresAt(),
                export.getDownloadedAt(),
                export.getDownloadCount(),
                export.isReady() && !export.isExpired());
    }
}
