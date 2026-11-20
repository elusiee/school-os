package com.empuci.school_mgt_system.modules.tenantlifecycle.service;

import com.empuci.school_mgt_system.modules.admin.entity.TenantExport;
import com.empuci.school_mgt_system.modules.admin.repository.TenantExportRepository;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.identity.service.TwoFactorAuthService;
import com.empuci.school_mgt_system.modules.organization.dto.response.OrganizationResponse;
import com.empuci.school_mgt_system.modules.tenantlifecycle.config.TenantLifecycleProperties;
import com.empuci.school_mgt_system.modules.tenantlifecycle.dto.TenantDeletionRequest;
import com.empuci.school_mgt_system.modules.tenantlifecycle.dto.TenantExportResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * School-owner facing lifecycle operations. Every destructive call re-authenticates the person and
 * is recorded in the platform audit log, which survives the school itself.
 */
@Slf4j
@Service
public class TenantLifecycleService {

    private final OrganizationLifecycleWriter writer;
    private final TenantExportRepository exports;
    private final TenantExportService exportService;
    private final TenantExportWorker exportWorker;
    private final TenantArchiveStore store;
    private final TenantLifecycleProperties properties;
    private final TwoFactorAuthService twoFactorAuth;
    private final PlatformAuditLogService platformAudit;
    private final NotificationService notificationService;
    private final PortalUrlBuilder portalUrlBuilder;

    public TenantLifecycleService(
            OrganizationLifecycleWriter writer,
            TenantExportRepository exports,
            TenantExportService exportService,
            TenantExportWorker exportWorker,
            TenantArchiveStore store,
            TenantLifecycleProperties properties,
            TwoFactorAuthService twoFactorAuth,
            PlatformAuditLogService platformAudit,
            NotificationService notificationService,
            PortalUrlBuilder portalUrlBuilder) {
        this.writer = writer;
        this.exports = exports;
        this.exportService = exportService;
        this.exportWorker = exportWorker;
        this.store = store;
        this.properties = properties;
        this.twoFactorAuth = twoFactorAuth;
        this.platformAudit = platformAudit;
        this.notificationService = notificationService;
        this.portalUrlBuilder = portalUrlBuilder;
    }

    public TenantExportResponse latestExport(UUID organizationId) {
        return exports.findFirstByOrganizationIdOrderByCreatedAtDesc(organizationId)
                .filter(this::isVisible)
                .map(TenantExportResponse::from)
                .orElse(null);
    }

    public List<TenantExportResponse> listExports(UUID organizationId) {
        return exports.findByOrganizationIdOrderByCreatedAtDesc(organizationId).stream()
                .filter(this::isVisible)
                .limit(10)
                .map(TenantExportResponse::from)
                .toList();
    }

    public TenantExportResponse requestExport(UUID organizationId, UUID actorId, String actorEmail) {
        OrganizationResponse organization = writer.read(organizationId);

        TenantExport latest = exports.findFirstByOrganizationIdOrderByCreatedAtDesc(organizationId).orElse(null);
        if (latest != null && (TenantExport.STATUS_PENDING.equals(latest.getStatus())
                || TenantExport.STATUS_RUNNING.equals(latest.getStatus()))) {
            return TenantExportResponse.from(latest);
        }
        if (latest != null && latest.isReady() && !latest.isExpired()
                && latest.getCreatedAt() != null
                && latest.getCreatedAt().isAfter(
                Instant.now().minus(properties.getOwnerExportCooldownMinutes(), ChronoUnit.MINUTES))) {
            return TenantExportResponse.from(latest);
        }

        TenantExport export = exportService.createPending(
                organizationId, organization.slug(), organization.name(),
                TenantExport.KIND_OWNER, "OWNER", actorId, actorEmail);
        exportWorker.run(export.getId());

        platformAudit.record(null, organizationId, actorId, "TENANT_EXPORT_REQUESTED",
                "ORGANIZATION", organizationId, "Owner requested a complete data export",
                null, null, Map.of("exportId", export.getId().toString()));

        notificationService.sendEmailNotification(
                new NotificationModel(
                        actorEmail,
                        EmailContext.TENANT_EXPORT_REQUESTED,
                        null,
                        Map.of(
                                "schoolName", organization.name(),
                                "schoolSlug", organization.slug(),
                                "schoolAddress", organization.address(),
                                "exportId", export.getId().toString()
                        )
                ),
                null
        );

        return TenantExportResponse.from(export);
    }

    public OrganizationResponse requestDeletion(UUID organizationId, UUID actorId, String actorEmail,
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
                    "Download a complete copy of your data before scheduling deletion.");
        }

        twoFactorAuth.verifyStepUp(actorId, organizationId, request.password(), request.code(),
                "school-deletion", ipAddress);

        OrganizationResponse updated = writer.markPending(organizationId, actorId, request.reason());

        platformAudit.record(null, organizationId, actorId, "SCHOOL_DELETION_REQUESTED",
                "ORGANIZATION", organizationId,
                "School owner scheduled the school and all of its data for deletion",
                ipAddress, userAgent, Map.of(
                        "scheduledFor", String.valueOf(updated.deletionScheduledFor()),
                        "reason", request.reason() == null ? "" : request.reason()));

        String scheduledFor = updated.deletionScheduledFor() != null
                ? updated.deletionScheduledFor().atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
                : "not set";
        String settingsUrl = portalUrlBuilder.getSettingsUrl(organization.slug());

        notificationService.sendEmailNotification(
                new NotificationModel(
                        actorEmail,
                        EmailContext.SCHOOL_DELETION_SCHEDULED,
                        null,
                        Map.of(
                                "schoolName", organization.name(),
                                "schoolSlug", organization.slug(),
                                "schoolAddress", organization.address(),
                                "scheduledFor", scheduledFor,
                                "graceDays", properties.getGraceDays(),
                                "deletionReason", request.reason() == null ? "No reason provided." : request.reason(),
                                "settingsUrl", settingsUrl
                        )
                ),
                null
        );

        log.warn("School {} ({}) was scheduled for deletion by owner {} until {}",
                organizationId, organization.slug(), actorEmail, updated.deletionScheduledFor());
        return updated;
    }

    public OrganizationResponse cancelDeletion(UUID organizationId, UUID actorId, String actorEmail,
                                                String ipAddress, String userAgent) {
        OrganizationResponse updated = writer.markActive(organizationId);

        platformAudit.record(null, organizationId, actorId, "SCHOOL_DELETION_CANCELLED",
                "ORGANIZATION", organizationId,
                "Scheduled deletion was cancelled; the school remains active",
                ipAddress, userAgent, Map.of("actorEmail", actorEmail == null ? "" : actorEmail));

        log.info("Scheduled deletion cancelled for school {} by {}", organizationId, actorEmail);
        return updated;
    }

    public TenantExport requireDownloadable(UUID organizationId, UUID exportId) {
        TenantExport export = exports.findById(exportId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Archive not found"));
        if (!export.getOrganizationId().equals(organizationId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Archive not found");
        }
        if (!export.isReady() || export.isExpired() || export.getStoragePath() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Archive is not available for download");
        }
        return export;
    }

    public InputStream openDownload(TenantExport export) throws IOException {
        return store.open(export.getStoragePath(), Boolean.TRUE.equals(export.getEncrypted()));
    }

    public void recordDownload(TenantExport export, UUID actorId, String actorEmail) {
        export.setDownloadedAt(Instant.now());
        export.setDownloadCount((export.getDownloadCount() == null ? 0 : export.getDownloadCount()) + 1);
        exports.save(export);
        platformAudit.record(null, export.getOrganizationId(), actorId, "TENANT_EXPORT_DOWNLOADED",
                "ORGANIZATION", export.getOrganizationId(), "Export archive downloaded",
                null, null, Map.of("exportId", export.getId().toString(),
                        "actorEmail", actorEmail == null ? "" : actorEmail));
    }

    private void requireSlug(OrganizationResponse organization, String confirmSlug) {
        if (confirmSlug == null || !confirmSlug.equalsIgnoreCase(organization.slug())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Type the school address exactly to confirm");
        }
    }

    private boolean isVisible(TenantExport export) {
        return !TenantExport.STATUS_EXPIRED.equals(export.getStatus());
    }
}
