package com.empuci.school_mgt_system.modules.tenantlifecycle.service;

import com.empuci.school_mgt_system.modules.admin.entity.TenantExport;
import com.empuci.school_mgt_system.modules.admin.entity.TenantTombstone;
import com.empuci.school_mgt_system.modules.admin.repository.TenantExportRepository;
import com.empuci.school_mgt_system.modules.admin.repository.TenantTombstoneRepository;
import com.empuci.school_mgt_system.modules.admin.service.AdminTwoFactorAuthService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.organization.dto.response.OrganizationResponse;
import com.empuci.school_mgt_system.modules.tenantlifecycle.config.TenantLifecycleProperties;
import com.empuci.school_mgt_system.modules.tenantlifecycle.dto.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Platform-administrator lifecycle operations. The destructive ones are split into separate
 * permissions and all require the administrator's password plus a second factor when enrolled.
 */
@Slf4j
@Service
public class PlatformTenantLifecycleService {

    private final OrganizationLifecycleWriter writer;
    private final TenantPurgeService purgeService;
    private final TenantRestoreService restoreService;
    private final TenantExportService exportService;
    private final TenantExportWorker exportWorker;
    private final TenantExportRepository exports;
    private final TenantTombstoneRepository tombstones;
    private final TenantArchiveStore store;
    private final TenantLifecycleProperties properties;
    private final AdminTwoFactorAuthService adminTwoFactorAuth;
    private final PlatformAuditLogService platformAudit;
    private final NotificationService notificationService;
    private final PortalUrlBuilder portalUrlBuilder;

    public PlatformTenantLifecycleService(
            OrganizationLifecycleWriter writer,
            TenantPurgeService purgeService,
            TenantRestoreService restoreService,
            TenantExportService exportService,
            TenantExportWorker exportWorker,
            TenantExportRepository exports,
            TenantTombstoneRepository tombstones,
            TenantArchiveStore store,
            TenantLifecycleProperties properties,
            AdminTwoFactorAuthService adminTwoFactorAuth,
            PlatformAuditLogService platformAudit,
            NotificationService notificationService,
            PortalUrlBuilder portalUrlBuilder) {
        this.writer = writer;
        this.purgeService = purgeService;
        this.restoreService = restoreService;
        this.exportService = exportService;
        this.exportWorker = exportWorker;
        this.exports = exports;
        this.tombstones = tombstones;
        this.store = store;
        this.properties = properties;
        this.adminTwoFactorAuth = adminTwoFactorAuth;
        this.platformAudit = platformAudit;
        this.notificationService = notificationService;
        this.portalUrlBuilder = portalUrlBuilder;
    }

    public List<TenantExportResponse> listExports(UUID organizationId) {
        return exports.findByOrganizationIdOrderByCreatedAtDesc(organizationId).stream()
                .limit(20)
                .map(TenantExportResponse::from)
                .toList();
    }

    public TenantExportResponse requestExport(UUID organizationId, UUID adminId, String adminEmail) {
        TenantPurgeService.OrganizationSnapshot organization = purgeService.readOrganization(organizationId);
        if (organization == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found");
        }

        TenantExport export = exportService.createPending(
                organizationId, organization.slug(), organization.name(),
                TenantExport.KIND_ADMIN, "ADMIN", adminId, adminEmail);
        exportWorker.run(export.getId());

        platformAudit.record(adminId, organizationId, null, "TENANT_EXPORT_REQUESTED",
                "ORGANIZATION", organizationId, "Platform administrator requested a complete data export",
                null, null, Map.of("exportId", export.getId().toString()));

        notificationService.sendEmailNotification(
                new NotificationModel(
                        adminEmail,
                        EmailContext.TENANT_EXPORT_REQUESTED,
                        null,
                        Map.of(
                                "schoolName", organization.name(),
                                "schoolSlug", organization.slug(),
                                "exportId", export.getId().toString()
                        )
                ),
                null
        );

        return TenantExportResponse.from(export);
    }

    public TenantExport requireDownloadable(UUID exportId) {
        TenantExport export = exports.findById(exportId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Archive not found"));
        if (!export.isReady() || export.isExpired() || export.getStoragePath() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Archive is not available for download");
        }
        return export;
    }

    public InputStream openDownload(TenantExport export) throws IOException {
        return store.open(export.getStoragePath(), Boolean.TRUE.equals(export.getEncrypted()));
    }

    public void recordDownload(TenantExport export, UUID adminId) {
        export.setDownloadedAt(Instant.now());
        export.setDownloadCount((export.getDownloadCount() == null ? 0 : export.getDownloadCount()) + 1);
        exports.save(export);
        platformAudit.record(adminId, export.getOrganizationId(), null, "TENANT_EXPORT_DOWNLOADED",
                "ORGANIZATION", export.getOrganizationId(), "Platform export archive downloaded",
                null, null, Map.of("exportId", export.getId().toString()));
    }

    public OrganizationResponse requestDeletion(UUID organizationId, UUID adminId, String adminEmail,
                                                TenantDeletionRequest request, String ipAddress,
                                                String userAgent) {
        OrganizationResponse organization = writer.read(organizationId);
        requireSlug(organization, request.confirmSlug());

        if ("PENDING_DELETION".equals(organization.lifecycleStatus().name())) {
            return organization;
        }
        if (!exports.existsByOrganizationIdAndStatusAndExpiresAtAfter(
                organizationId, TenantExport.STATUS_READY, Instant.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Create and verify a complete archive before scheduling deletion.");
        }

        adminTwoFactorAuth.verifyStepUp(adminId, request.password(), request.code(),
                "organization-deletion", ipAddress);

        OrganizationResponse updated = writer.markPending(organizationId, adminId, request.reason());

        platformAudit.record(adminId, organizationId, null, "ORGANIZATION_DELETION_SCHEDULED",
                "ORGANIZATION", organizationId,
                "Platform administrator scheduled the school and all of its data for deletion",
                ipAddress, userAgent, Map.of(
                        "scheduledFor", String.valueOf(updated.deletionScheduledFor()),
                        "reason", request.reason() == null ? "" : request.reason(),
                        "adminEmail", adminEmail == null ? "" : adminEmail));

        String scheduledFor = updated.deletionScheduledFor() != null
                ? updated.deletionScheduledFor().atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
                : "not set";
        String settingsUrl = portalUrlBuilder.getSettingsUrl(organization.slug());
        String recipientEmail = organization.email() != null ? organization.email() : adminEmail;

        notificationService.sendEmailNotification(
                new NotificationModel(
                        recipientEmail,
                        EmailContext.SCHOOL_DELETION_SCHEDULED,
                        null,
                        Map.of(
                                "schoolName", organization.name(),
                                "schoolSlug", organization.slug(),
                                "scheduledFor", scheduledFor,
                                "graceDays", properties.getGraceDays(),
                                "deletionReason", request.reason() == null ? "No reason provided." : request.reason(),
                                "settingsUrl", settingsUrl
                        )
                ),
                null
        );

        log.warn("Organization {} ({}) scheduled for deletion by admin {}",
                organizationId, organization.slug(), adminEmail);
        return updated;
    }

    public OrganizationResponse cancelDeletion(UUID organizationId, UUID adminId, String adminEmail,
                                               String ipAddress, String userAgent) {
        OrganizationResponse updated = writer.markActive(organizationId);

        platformAudit.record(adminId, organizationId, null, "ORGANIZATION_DELETION_CANCELLED",
                "ORGANIZATION", organizationId, "Scheduled deletion cancelled",
                ipAddress, userAgent, Map.of("adminEmail", adminEmail == null ? "" : adminEmail));
        return updated;
    }

    public TenantPurgeService.PurgeResult forcePurge(UUID organizationId, UUID adminId, String adminEmail,
                                                     TenantDeletionRequest request, String ipAddress,
                                                     String userAgent) {
        TenantPurgeService.OrganizationSnapshot organization = purgeService.readOrganization(organizationId);
        if (organization == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found");
        }
        if (request.confirmSlug() == null
                || !request.confirmSlug().equalsIgnoreCase(organization.slug())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Type the school address exactly to confirm");
        }

        adminTwoFactorAuth.verifyStepUp(adminId, request.password(), request.code(),
                "organization-purge", ipAddress);

        TenantPurgeService.PurgeResult result = purgeService.purge(
                organizationId, "ADMIN", adminId, adminEmail, request.reason(), true);

        platformAudit.record(adminId, organizationId, null, "ORGANIZATION_FORCE_PURGED",
                "ORGANIZATION", organizationId,
                "Platform administrator forced an immediate purge", ipAddress, userAgent,
                Map.of("tablesDeleted", result.tablesDeleted(),
                        "filesDeleted", result.filesDeleted()));
        return result;
    }

    public List<TenantArchiveResponse> listArchives() {
        List<TenantArchiveResponse> archives = new ArrayList<>();
        for (TenantTombstone tombstone : tombstones.findByRestoredAtIsNullOrderByPurgedAtDesc()) {
            TenantExport archive = tombstone.getArchiveExportId() == null
                    ? null
                    : exports.findById(tombstone.getArchiveExportId()).orElse(null);
            archives.add(TenantArchiveResponse.from(tombstone, archive));
        }
        return archives;
    }

    public TenantRestoreService.RestoreResult restore(UUID exportId, TenantRestoreRequest request,
                                                      UUID adminId, String adminEmail,
                                                      String ipAddress, String userAgent) {
        adminTwoFactorAuth.verifyStepUp(adminId, request.password(), request.code(),
                "organization-restore", ipAddress);

        TenantRestoreService.RestoreResult result = restoreService.restore(
                exportId, request.confirmSlug(), "ADMIN", adminId, adminEmail);

        platformAudit.record(adminId, result.organizationId(), null, "ORGANIZATION_RESTORE_COMPLETED",
                "ORGANIZATION", result.organizationId(),
                "Platform administrator restored a school from an archive", ipAddress, userAgent,
                Map.of("archiveExportId", exportId.toString(), "slug", result.slug()));
        return result;
    }

    public TenantRestoreService.RestoreResult importArchive(Path uploadedZip, String confirmSlug,
                                                            String password, String code,
                                                            UUID adminId, String adminEmail,
                                                            String ipAddress, String userAgent) {
        adminTwoFactorAuth.verifyStepUp(adminId, password, code, "organization-restore", ipAddress);
        TenantRestoreService.RestoreResult result = restoreService.importArchive(
                uploadedZip, confirmSlug, "ADMIN", adminId, adminEmail);
        platformAudit.record(adminId, result.organizationId(), null, "ORGANIZATION_IMPORT_COMPLETED",
                "ORGANIZATION", result.organizationId(),
                "Platform administrator restored a school from an uploaded archive",
                ipAddress, userAgent, Map.of("slug", result.slug()));
        return result;
    }

    public void deleteArchive(UUID exportId, UUID adminId, String ipAddress, String userAgent) {
        TenantExport export = exports.findById(exportId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Archive not found"));
        store.deleteQuietly(export.getStoragePath());
        export.setStatus(TenantExport.STATUS_EXPIRED);
        export.setFailureReason("Deleted by a platform administrator");
        exports.save(export);
        platformAudit.record(adminId, export.getOrganizationId(), null, "TENANT_ARCHIVE_DELETED",
                "ORGANIZATION", export.getOrganizationId(),
                "The restorable archive was deleted by an administrator",
                ipAddress, userAgent, Map.of("exportId", exportId.toString()));
    }

    /** Called by the sweep: removes files for archives whose retention has elapsed. */
    public int expireArchives() {
        Instant now = Instant.now();
        List<TenantExport> expired = exports.findByStatusAndExpiresAtBefore(TenantExport.STATUS_READY, now);
        for (TenantExport export : expired) {
            store.deleteQuietly(export.getStoragePath());
            export.setStatus(TenantExport.STATUS_EXPIRED);
            exports.save(export);
        }
        return expired.size();
    }

    public int recoverStaleExports() {
        int recovered = 0;
        Instant cutoff = Instant.now().minus(2, ChronoUnit.HOURS);
        for (TenantExport export : exports.findAll()) {
            if (TenantExport.STATUS_RUNNING.equals(export.getStatus())
                    && export.getStartedAt() != null && export.getStartedAt().isBefore(cutoff)) {
                export.setStatus(TenantExport.STATUS_FAILED);
                export.setFailureReason("Export worker stopped before completing the archive");
                exports.save(export);
                recovered++;
            }
        }
        return recovered;
    }

    private void requireSlug(OrganizationResponse organization, String confirmSlug) {
        if (confirmSlug == null || !confirmSlug.equalsIgnoreCase(organization.slug())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Type the school address exactly to confirm");
        }
    }
}
