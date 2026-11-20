package com.empuci.school_mgt_system.modules.tenantlifecycle.service;

import com.empuci.school_mgt_system.modules.admin.entity.TenantExport;
import com.empuci.school_mgt_system.modules.admin.entity.TenantTombstone;
import com.empuci.school_mgt_system.modules.admin.repository.TenantExportRepository;
import com.empuci.school_mgt_system.modules.admin.repository.TenantTombstoneRepository;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.modules.tenantlifecycle.config.TenantLifecycleProperties;
import com.empuci.school_mgt_system.modules.tenantlifecycle.inventory.TenantDataInventory;
import com.empuci.school_mgt_system.modules.tenantlifecycle.inventory.TenantDataInventory.TablePlan;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

/**
 * Deletes every row that belongs to one school, in foreign-key-safe order.
 *
 * <p>The school shares the schema with every other school, so this is a guarded, ordered
 * {@code DELETE} walk rather than a schema/database drop. Children are removed before parents;
 * tables that have no {@code organization_id} are reached through their parent's predicate. The
 * schema's own {@code ON DELETE SET NULL} rules keep the retained privacy-request trail consistent.</p>
 *
 * <p>Safety invariants:</p>
 * <ul>
 *   <li>a verified {@code READY} archive must exist before the first row is deleted;</li>
 *   <li>the organization row is locked and re-checked inside the deleting transaction;</li>
 *   <li>the deletion only ever names one organization id.</li>
 * </ul>
 */
@Slf4j
@Service
public class TenantPurgeService {

    private final DataSource schoolDataSource;
    private final TenantDataInventory inventory;
    private final TenantExportService exportService;
    private final TenantExportRepository exports;
    private final TenantTombstoneRepository tombstones;
    private final TenantArchiveStore store;
    private final TenantLifecycleProperties properties;
    private final PlatformAuditLogService platformAudit;
    private final NotificationService notificationService;
    private final String assetsDirectory;
    private final String supportDirectory;

    public TenantPurgeService(
            @Qualifier("schoolDataSource") DataSource schoolDataSource,
            TenantDataInventory inventory,
            TenantExportService exportService,
            TenantExportRepository exports,
            TenantTombstoneRepository tombstones,
            TenantArchiveStore store,
            TenantLifecycleProperties properties,
            PlatformAuditLogService platformAudit,
            NotificationService notificationService,
            @Value("${app.assets.storage.directory:data/assets}") String assetsDirectory,
            @Value("${app.support.storage.directory:data/support-attachments}") String supportDirectory) {
        this.schoolDataSource = schoolDataSource;
        this.inventory = inventory;
        this.exportService = exportService;
        this.exports = exports;
        this.tombstones = tombstones;
        this.store = store;
        this.properties = properties;
        this.platformAudit = platformAudit;
        this.notificationService = notificationService;
        this.assetsDirectory = assetsDirectory;
        this.supportDirectory = supportDirectory;
    }

    public record OrganizationSnapshot(UUID id, String name, String slug, String email, String lifecycleStatus,
                                        Instant requestedAt, UUID requestedBy, String reason) {
    }

    public record PurgeResult(UUID organizationId, String slug, String name, UUID archiveExportId,
                              int tablesDeleted, long filesDeleted, Instant purgedAt,
                              boolean alreadyPurged) {
    }

    /**
     * Purges one school. {@code force} skips the remaining grace period but never skips the
     * mandatory archive.
     */
    public PurgeResult purge(UUID organizationId, String actorKind, UUID actorId, String actorEmail,
                             String reasonOverride, boolean force) {
        OrganizationSnapshot organization = readOrganization(organizationId);
        if (organization == null) {
            TenantTombstone tombstone = tombstones
                    .findFirstByOrganizationIdAndRestoredAtIsNull(organizationId).orElse(null);
            if (tombstone == null) {
                throw new IllegalStateException("Organization does not exist");
            }
            return new PurgeResult(tombstone.getOrganizationId(), tombstone.getSlug(), tombstone.getName(),
                    tombstone.getArchiveExportId(), 0, 0,
                    tombstone.getPurgedAt() == null ? Instant.now() : tombstone.getPurgedAt(), true);
        }

        if (!"PENDING_DELETION".equals(organization.lifecycleStatus()) && !force) {
            throw new IllegalStateException(
                    "Organization is not scheduled for deletion; a force purge is required");
        }

        String reason = reasonOverride != null && !reasonOverride.isBlank()
                ? reasonOverride
                : organization.reason();

        // 1. A complete, final archive is mandatory. It is generated immediately before the wipe
        //    so late writes are included, then verified against its recorded checksum.
        TenantExport archive = exportService.createAndRun(
                organization.id(), organization.slug(), organization.name(),
                TenantExport.KIND_PRE_PURGE, actorKind, actorId, actorEmail);
        if (archive == null || !archive.isReady()) {
            throw new IllegalStateException("Pre-purge archive was not produced; refusing to delete anything");
        }
        verifyArchive(archive);

        // 2. Wipe the tenant rows in one transaction.
        int tablesDeleted = wipe(organization.id());

        // 3. Remove the files the rows pointed at.
        long filesDeleted = deleteDirectory(Paths.get(assetsDirectory), organization.id())
                + deleteDirectory(Paths.get(supportDirectory), organization.id());

        // 4. Record the tombstone and the audit trail in the platform database, which survives.
        Instant purgedAt = Instant.now();
        TenantTombstone tombstone = tombstones
                .findFirstByOrganizationIdAndRestoredAtIsNull(organization.id())
                .orElseGet(TenantTombstone::new);
        tombstone.setOrganizationId(organization.id());
        tombstone.setSlug(organization.slug());
        tombstone.setName(organization.name());
        tombstone.setRequestedByKind(actorKind);
        tombstone.setRequestedById(actorId);
        tombstone.setRequestedByEmail(actorEmail);
        tombstone.setReason(reason);
        tombstone.setRequestedAt(organization.requestedAt() == null ? purgedAt : organization.requestedAt());
        tombstone.setPurgedAt(purgedAt);
        tombstone.setArchiveExportId(archive.getId());
        tombstone.setSlugReservedUntil(purgedAt.plus(properties.getSlugReservationDays(), ChronoUnit.DAYS));
        tombstone.setRestoredAt(null);
        tombstone.setRestoredOrganizationId(null);
        tombstones.save(tombstone);

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("slug", organization.slug());
        metadata.put("archiveExportId", archive.getId().toString());
        metadata.put("tablesDeleted", tablesDeleted);
        metadata.put("filesDeleted", filesDeleted);
        metadata.put("forced", force);
        platformAudit.record(
                "ADMIN".equals(actorKind) ? actorId : null,
                organization.id(),
                null,
                "ORGANIZATION_PURGED",
                "ORGANIZATION",
                organization.id(),
                "All tenant data was permanently deleted after a verified archive was produced",
                null, null, metadata);

        log.info("Purged organization {} ({}) with archive {} ({} tables, {} files)",
                organization.id(), organization.slug(), archive.getId(), tablesDeleted, filesDeleted);

        String recipientEmail = (organization.email() != null && !organization.email().isBlank())
                ? organization.email()
                : (tombstone.getRequestedByEmail() != null ? tombstone.getRequestedByEmail() : null);
        if (recipientEmail != null && !recipientEmail.isBlank()) {
            String purgedAtFormatted = purgedAt != null
                    ? purgedAt.atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
                    : "not set";
            String retentionDays = String.valueOf(properties.getArchiveRetentionDays());

            notificationService.sendEmailNotification(
                    new NotificationModel(
                            recipientEmail,
                            EmailContext.SCHOOL_DATA_DELETED,
                            null,
                            Map.of(
                                    "schoolName", organization.name(),
                                    "schoolSlug", organization.slug(),
                                    "schoolAddress", organization.email(),
                                    "purgedAt", purgedAtFormatted,
                                    "archiveId", archive.getId().toString(),
                                    "retentionDays", retentionDays
                            )
                    ),
                    null
            );
        }

        return new PurgeResult(organization.id(), organization.slug(), organization.name(),
                archive.getId(), tablesDeleted, filesDeleted, purgedAt, false);
    }

    private void verifyArchive(TenantExport archive) {
        if (archive.getStoragePath() == null) {
            throw new IllegalStateException("Archive has no stored file");
        }
        Path file = store.resolve(archive.getStoragePath());
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("Archive file is missing");
        }
        String sha = store.sha256(file);
        if (archive.getSha256() != null && !archive.getSha256().equals(sha)) {
            throw new IllegalStateException("Archive checksum does not match its metadata");
        }
    }

    private int wipe(UUID organizationId) {
        try (Connection connection = schoolDataSource.getConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                lock(connection, organizationId);

                try (PreparedStatement check = connection.prepareStatement(
                        "SELECT lifecycle_status FROM organizations WHERE id = ? FOR UPDATE")) {
                    check.setObject(1, organizationId);
                    try (ResultSet rs = check.executeQuery()) {
                        if (!rs.next()) {
                            connection.rollback();
                            return 0;
                        }
                    }
                }

                int tables = 0;
                for (TablePlan plan : inventory.tablesInDeleteOrder()) {
                    if (!plan.table().matches("^[a-z_][a-z0-9_]*$")) {
                        throw new IllegalStateException("Unsafe table name in inventory");
                    }
                    String sql = "DELETE FROM " + plan.table() + " WHERE " + plan.organizationPredicate();
                    try (PreparedStatement statement = connection.prepareStatement(sql)) {
                        TenantDataInventory.bindPredicate(statement, plan.organizationPredicate(), organizationId);
                        statement.executeUpdate();
                    }
                    tables++;
                }

                try (PreparedStatement deleteOrg = connection.prepareStatement(
                        "DELETE FROM organizations WHERE id = ?")) {
                    deleteOrg.setObject(1, organizationId);
                    if (deleteOrg.executeUpdate() == 0) {
                        connection.rollback();
                        return 0;
                    }
                }

                connection.commit();
                return tables;
            } catch (Exception e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Tenant wipe failed: " + e.getMessage(), e);
        }
    }

    private void lock(Connection connection, UUID organizationId) throws SQLException {
        long key = organizationId.getMostSignificantBits() ^ organizationId.getLeastSignificantBits();
        try (PreparedStatement lock = connection.prepareStatement("SELECT pg_advisory_xact_lock(?)")) {
            lock.setLong(1, key);
            lock.execute();
        }
        try (PreparedStatement timeout = connection.prepareStatement("SET LOCAL lock_timeout = '30s'")) {
            timeout.execute();
        }
    }

    public OrganizationSnapshot readOrganization(UUID organizationId) {
        try (Connection connection = schoolDataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, name, slug, email, lifecycle_status, deletion_requested_at, " +
                             "deletion_requested_by, deletion_reason FROM organizations WHERE id = ?")) {
            statement.setObject(1, organizationId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) return null;
                return new OrganizationSnapshot(
                        rs.getObject(1, UUID.class),
                        rs.getString(2),
                        rs.getString(3),
                        rs.getString(4),
                        rs.getString(5),
                        rs.getObject(6) == null ? null : rs.getTimestamp(6).toInstant(),
                        rs.getObject(7, UUID.class),
                        rs.getString(8));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read organization", e);
        }
    }

    /** Deletes a school's private storage directory and returns the number of files removed. */
    public long deleteDirectory(Path baseDirectory, UUID organizationId) {
        Path base = baseDirectory.toAbsolutePath().normalize();
        Path target = base.resolve(organizationId.toString()).normalize();
        if (!target.startsWith(base) || !Files.exists(target)) return 0;
        AtomicLong count = new AtomicLong();
        try (Stream<Path> walk = Files.walk(target)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    if (Files.deleteIfExists(path)) count.incrementAndGet();
                } catch (IOException e) {
                    log.warn("Could not delete {}: {}", path, e.getMessage());
                }
            });
        } catch (IOException e) {
            log.warn("Could not walk tenant storage {}: {}", target, e.getMessage());
        }
        return count.get();
    }
}
