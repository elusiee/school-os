package com.empuci.school_mgt_system.modules.tenantlifecycle.service;

import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hourly housekeeping: purge schools whose grace period has elapsed, expire old archives, and
 * release exports abandoned by a crashed worker.
 *
 * <p>A purge failure is never fatal to the sweep: the school simply stays in
 * {@code PENDING_DELETION} and is retried on the next pass, while the platform audit log records
 * that an attempt failed.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.deletion.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class TenantLifecycleScheduler {

    private final DataSource schoolDataSource;
    private final TenantPurgeService purgeService;
    private final PlatformTenantLifecycleService platformLifecycle;
    private final PlatformAuditLogService platformAudit;

    @Scheduled(
            fixedDelayString = "${app.deletion.sweep-delay-ms:900000}",
            initialDelayString = "${app.deletion.sweep-initial-delay-ms:120000}")
    public void sweep() {
        int expired = platformLifecycle.expireArchives();
        int recovered = platformLifecycle.recoverStaleExports();
        if (expired > 0 || recovered > 0) {
            log.info("Tenant lifecycle sweep: {} archives expired, {} stale exports released",
                    expired, recovered);
        }

        for (UUID organizationId : dueOrganizations()) {
            try {
                purgeService.purge(organizationId, "SYSTEM", null, null, null, false);
            } catch (Exception e) {
                log.error("Scheduled purge failed for organization {}", organizationId, e);
                platformAudit.record(null, organizationId, null, "ORGANIZATION_PURGE_FAILED",
                        "ORGANIZATION", organizationId,
                        "Scheduled purge failed and will be retried",
                        null, null, Map.of(
                                "error", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            }
        }
    }

    private List<UUID> dueOrganizations() {
        List<UUID> due = new ArrayList<>();
        String sql = "SELECT id FROM organizations " +
                "WHERE lifecycle_status = 'PENDING_DELETION' " +
                "  AND deletion_scheduled_for IS NOT NULL " +
                "  AND deletion_scheduled_for <= now() " +
                "ORDER BY deletion_scheduled_for LIMIT 5";
        try (Connection connection = schoolDataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(30);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    due.add(rs.getObject(1, UUID.class));
                }
            }
        } catch (Exception e) {
            log.error("Could not read schools due for deletion", e);
        }
        return due;
    }
}
