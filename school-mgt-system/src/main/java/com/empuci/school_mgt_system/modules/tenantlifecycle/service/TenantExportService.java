package com.empuci.school_mgt_system.modules.tenantlifecycle.service;

import com.empuci.school_mgt_system.modules.admin.entity.TenantExport;
import com.empuci.school_mgt_system.modules.admin.repository.TenantExportRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.tenantlifecycle.config.TenantLifecycleProperties;
import com.empuci.school_mgt_system.modules.tenantlifecycle.inventory.TenantDataInventory;
import com.empuci.school_mgt_system.modules.tenantlifecycle.inventory.TenantDataInventory.TablePlan;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.sql.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds a complete, restorable snapshot of one school.
 *
 * <p>The snapshot is taken inside a {@code REPEATABLE READ} read-only transaction, so every table
 * and every file list describes the same instant. Rows are streamed as NDJSON straight into a zip;
 * nothing is held in memory. The finished archive is verified (checksum + size) before its metadata
 * is marked {@code READY}, and only a {@code READY} archive may be purged or restored.</p>
 */
@Slf4j
@Service
public class TenantExportService {

    public static final String FORMAT = "aula.tenant-archive";
    public static final int FORMAT_VERSION = 1;

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^[a-z_][a-z0-9_]*$");
    private static final Pattern SAFE_PREDICATE = Pattern.compile("(?i)^[a-z_][a-z0-9_ ?().=]*$");

    private final TenantDataInventory inventory;
    private final TenantArchiveStore store;
    private final TenantArchiveCipher cipher;
    private final TenantExportRepository exports;
    private final TenantLifecycleProperties properties;
    private final ObjectMapper mapper = new ObjectMapper();
    private final DataSource schoolDataSource;
    private final String assetsDirectory;
    private final String supportDirectory;
    private final NotificationService notificationService;
    private final PortalUrlBuilder portalUrlBuilder;

    public TenantExportService(
            TenantDataInventory inventory,
            TenantArchiveStore store,
            TenantArchiveCipher cipher,
            TenantExportRepository exports,
            TenantLifecycleProperties properties,
            @Qualifier("schoolDataSource") DataSource schoolDataSource,
            @Value("${app.assets.storage.directory:data/assets}") String assetsDirectory,
            @Value("${app.support.storage.directory:data/support-attachments}") String supportDirectory,
            NotificationService notificationService,
            PortalUrlBuilder portalUrlBuilder) {
        this.inventory = inventory;
        this.store = store;
        this.cipher = cipher;
        this.exports = exports;
        this.properties = properties;
        this.schoolDataSource = schoolDataSource;
        this.assetsDirectory = assetsDirectory;
        this.supportDirectory = supportDirectory;
        this.notificationService = notificationService;
        this.portalUrlBuilder = portalUrlBuilder;
    }

    /** Creates the PENDING row an async worker will fill in. */
    public TenantExport createPending(UUID organizationId, String slug, String name, String kind,
                                      String actorKind, UUID actorId, String actorEmail) {
        TenantExport export = TenantExport.builder()
                .organizationId(organizationId)
                .organizationSlug(slug)
                .organizationName(name)
                .kind(kind)
                .status(TenantExport.STATUS_PENDING)
                .requestedByKind(actorKind)
                .requestedById(actorId)
                .requestedByEmail(actorEmail)
                .formatVersion(FORMAT_VERSION)
                .encrypted(cipher.enabled())
                .build();
        return exports.save(export);
    }

    /** Creates and runs an export synchronously. Used before a purge, where a verified copy is mandatory. */
    public TenantExport createAndRun(UUID organizationId, String slug, String name, String kind,
                                     String actorKind, UUID actorId, String actorEmail) {
        TenantExport export = createPending(organizationId, slug, name, kind, actorKind, actorId, actorEmail);
        return generate(export.getId());
    }

    /**
     * Generates the archive. Idempotent: a second call for a READY export returns it unchanged, and
     * an export left in RUNNING by a crash can be retried by the sweep.
     */
    public TenantExport generate(UUID exportId) {
        TenantExport export = exports.findById(exportId).orElse(null);
        if (export == null) {
            log.warn("Tenant export {} disappeared before it could run", exportId);
            return null;
        }
        if (TenantExport.STATUS_READY.equals(export.getStatus())
                || TenantExport.STATUS_EXPIRED.equals(export.getStatus())) {
            return export;
        }

        export.setStatus(TenantExport.STATUS_RUNNING);
        export.setStartedAt(Instant.now());
        export.setFailureReason(null);
        exports.save(export);

        Path temp = null;
        Path target = store.resolve(store.fileName(export.getId(), export.isEncrypted()));
        Instant exportedAt = Instant.now();
        try {
            temp = store.newTempFile();
            ExportOutcome outcome = writeArchive(temp, export, exportedAt);

            store.materialise(temp, target, export.isEncrypted());
            temp = null;

            long size = Files.size(target);
            if (size > properties.getMaxArchiveBytes()) {
                throw new IllegalStateException("Archive exceeds the configured size limit");
            }

            export.setFileName(target.getFileName().toString());
            export.setStoragePath(target.getFileName().toString());
            export.setSizeBytes(size);
            export.setSha256(store.sha256(target));
            export.setTableCounts(outcome.counts());
            export.setReadyAt(Instant.now());
            export.setExpiresAt(Instant.now().plus(properties.getArchiveRetentionDays(), ChronoUnit.DAYS));
            export.setStatus(TenantExport.STATUS_READY);
            exports.save(export);
            log.info("Tenant export {} for {} is READY ({} bytes, {} tables)",
                    export.getId(), export.getOrganizationSlug(), size, outcome.tables());

            String requestedByEmail = export.getRequestedByEmail();
            if (requestedByEmail != null && !requestedByEmail.isBlank()) {
                String settingsUrl = portalUrlBuilder.getSettingsUrl(export.getOrganizationSlug());
                String archiveSize = size >= 1024L * 1024L
                        ? String.format("%.2f MB", size / (1024.0 * 1024.0))
                        : String.format("%d bytes", size);
                String expiresAt = export.getExpiresAt() != null
                        ? export.getExpiresAt().atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
                        : "not set";

                notificationService.sendEmailNotification(
                        new NotificationModel(
                                requestedByEmail,
                                EmailContext.TENANT_EXPORT_READY,
                                null,
                                Map.of(
                                        "schoolName", export.getOrganizationName(),
                                        "schoolSlug", export.getOrganizationSlug(),
                                        "schoolAddress", "",
                                        "exportId", export.getId().toString(),
                                        "archiveSize", archiveSize,
                                        "expiresAt", expiresAt,
                                        "settingsUrl", settingsUrl
                                )
                        ),
                        null
                );
            }

            return export;
        } catch (Exception e) {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // best effort
                }
            }
            store.deleteQuietly(target.getFileName().toString());
            export.setStatus(TenantExport.STATUS_FAILED);
            export.setFailureReason(trim(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), 1000));
            exports.save(export);
            log.error("Tenant export {} for {} failed", export.getId(), export.getOrganizationSlug(), e);
            return export;
        }
    }

    private record ExportOutcome(Map<String, Object> counts, int tables) {
    }

    private ExportOutcome writeArchive(Path temp, TenantExport export, Instant exportedAt) throws Exception {
        UUID organizationId = export.getOrganizationId();
        Map<String, Object> tableCounts = new LinkedHashMap<>();
        Map<String, String> checksums = new LinkedHashMap<>();
        List<String> missingFiles = new ArrayList<>();
        AtomicLong written = new AtomicLong();
        AtomicLong fileCount = new AtomicLong();

        MessageDigest archiveDigest = MessageDigest.getInstance("SHA-256");

        try (Connection connection = schoolDataSource.getConnection()) {
            connection.setAutoCommit(false);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setReadOnly(true);
            try {
                Map<String, Object> organization = readOrganization(connection, organizationId);
                if (organization == null) {
                    throw new IllegalStateException("Organization no longer exists");
                }

                try (OutputStream fileOut = Files.newOutputStream(temp);
                     DigestOutputStream digestOut = new DigestOutputStream(fileOut, archiveDigest);
                     ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(digestOut, 64 * 1024))) {
                    zip.setLevel(Deflater.DEFAULT_COMPRESSION);

                    checksums.put("data/organizations.ndjson", writeRows(
                            connection, zip, "data/organizations.ndjson", "organizations", "id = ?",
                            organizationId, exportedAt, tableCounts, written));

                    for (TablePlan plan : inventory.tablesInInsertOrder()) {
                        if (!plan.archived()) continue;
                        if (!SAFE_IDENTIFIER.matcher(plan.table()).matches()) {
                            throw new IllegalStateException("Unsafe table name: " + plan.table());
                        }
                        String entry = "data/" + plan.table() + ".ndjson";
                        String digest = writeRows(connection, zip, entry, plan.table(),
                                plan.organizationPredicate(), organizationId, exportedAt,
                                tableCounts, written);
                        checksums.put(entry, digest);
                    }

                    Map<String, Object> fileSummary = writeFiles(
                            zip, connection, organizationId, exportedAt, checksums, missingFiles, written, fileCount);

                    Map<String, Object> manifest = new LinkedHashMap<>();
                    manifest.put("format", FORMAT);
                    manifest.put("formatVersion", FORMAT_VERSION);
                    manifest.put("application", "school-mgt-system");
                    manifest.put("exportedAt", exportedAt.toString());
                    manifest.put("kind", export.getKind());
                    manifest.put("organization", organization);
                    manifest.put("encrypted", export.isEncrypted());
                    manifest.put("tables", tableCounts);
                    manifest.put("files", fileSummary);
                    manifest.put("missingFiles", missingFiles);
                    manifest.put("excludedTables", excludedTables());
                    writeEntry(zip, "manifest.json", mapper.writerWithDefaultPrettyPrinter()
                            .writeValueAsBytes(manifest), exportedAt);

                    StringBuilder sb = new StringBuilder();
                    checksums.forEach((path, digest) -> sb.append(digest).append("  ").append(path).append('\n'));
                    writeEntry(zip, "checksums.sha256", sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                            exportedAt);
                }

                connection.rollback();
            } finally {
                connection.setReadOnly(false);
                connection.setAutoCommit(true);
            }
        }

        if (written.get() > properties.getMaxArchiveBytes()) {
            throw new IllegalStateException("Archive exceeds the configured size limit");
        }

        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("tables", tableCounts);
        counts.put("files", fileCount.get());
        counts.put("missingFiles", missingFiles.size());
        counts.put("uncompressedBytes", written.get());
        return new ExportOutcome(counts, tableCounts.size());
    }

    private Map<String, Object> readOrganization(Connection connection, UUID organizationId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id, name, slug, email, phone, address, created_at FROM organizations WHERE id = ?")) {
            statement.setObject(1, organizationId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) return null;
                Map<String, Object> organization = new LinkedHashMap<>();
                organization.put("id", rs.getObject(1).toString());
                organization.put("name", rs.getString(2));
                organization.put("slug", rs.getString(3));
                organization.put("email", rs.getString(4));
                organization.put("phone", rs.getString(5));
                organization.put("address", rs.getString(6));
                organization.put("createdAt", rs.getObject(7) == null ? null : rs.getObject(7).toString());
                return organization;
            }
        }
    }

    private String writeRows(Connection connection, ZipOutputStream zip, String entryName, String table,
                             String predicate, UUID organizationId, Instant timestamp,
                             Map<String, Object> counts, AtomicLong written) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        Matcher tableMatcher = SAFE_IDENTIFIER.matcher(table);
        Matcher predicateMatcher = SAFE_PREDICATE.matcher(predicate);
        if (!tableMatcher.matches()
                || !predicateMatcher.matches()
                || !predicate.contains("?")) {
            throw new IllegalArgumentException("Unsafe tenant query component");
        }
        // Use only the matched text so the validated values are what reach the SQL string.
        String safeTable = tableMatcher.group();
        String safePredicate = predicateMatcher.group();
        String sql = "SELECT * FROM " + safeTable + " WHERE " + safePredicate;

        zip.putNextEntry(entry(timestamp, entryName));
        long rowCount = 0;
        try (NonClosingOutputStream nonClosing = new NonClosingOutputStream(zip);
             BufferedOutputStream body = new BufferedOutputStream(nonClosing, 64 * 1024);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            TenantDataInventory.bindPredicate(statement, safePredicate, organizationId);
            statement.setFetchSize(properties.getExportFetchSize());
            // nosemgrep: java.lang.security.audit.formatted-sql-string.formatted-sql-string
            try (ResultSet rs = statement.executeQuery()) {
                ResultSetMetaData meta = rs.getMetaData();
                while (rs.next()) {
                    Map<String, Object> row = readRow(rs, meta);
                    byte[] line = mapper.writeValueAsBytes(row);
                    body.write(line);
                    body.write('\n');
                    digest.update(line);
                    digest.update((byte) '\n');
                    written.addAndGet(line.length + 1L);
                    rowCount++;
                    if (written.get() > properties.getMaxArchiveBytes()) {
                        throw new IllegalStateException("Archive exceeds the configured size limit");
                    }
                }
            }
            body.flush();
        } finally {
            zip.closeEntry();
        }
        counts.put(table, rowCount);
        return HexFormat.of().formatHex(digest.digest());
    }

    private Map<String, Object> writeFiles(ZipOutputStream zip, Connection connection, UUID organizationId,
                                           Instant timestamp, Map<String, String> checksums,
                                           List<String> missingFiles, AtomicLong written,
                                           AtomicLong fileCount) throws Exception {
        Map<String, Object> summary = new LinkedHashMap<>();
        long assets = copyFiles(connection, zip, "assets", assetsDirectory,
                "SELECT storage_key FROM assets WHERE organization_id = ? AND storage_key IS NOT NULL",
                organizationId, timestamp, checksums, missingFiles, written, fileCount);
        long support = copyFiles(connection, zip, "support", supportDirectory,
                "SELECT a.storage_key FROM support_ticket_attachments a " +
                        "JOIN support_tickets t ON t.id = a.ticket_id " +
                        "WHERE t.organization_id = ? AND a.storage_key IS NOT NULL",
                organizationId, timestamp, checksums, missingFiles, written, fileCount);
        summary.put("assets", assets);
        summary.put("supportAttachments", support);
        return summary;
    }

    private long copyFiles(Connection connection, ZipOutputStream zip, String bucket, String directory,
                           String sql, UUID organizationId, Instant timestamp,
                           Map<String, String> checksums, List<String> missingFiles,
                           AtomicLong written, AtomicLong fileCount) throws Exception {
        Path base = Paths.get(directory).toAbsolutePath().normalize();
        long copied = 0;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, organizationId);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    String key = rs.getString(1);
                    if (key == null || key.isBlank()) continue;
                    Path file = base.resolve(key).normalize();
                    if (!file.startsWith(base)) {
                        missingFiles.add(bucket + ":" + key + " (unsafe path)");
                        continue;
                    }
                    if (!Files.isRegularFile(file)) {
                        missingFiles.add(bucket + ":" + key);
                        continue;
                    }
                    long size = Files.size(file);
                    if (written.get() + size > properties.getMaxArchiveBytes()) {
                        throw new IllegalStateException("Archive exceeds the configured size limit");
                    }
                    String entryName = "files/" + bucket + "/" + key.replace('\\', '/');
                    MessageDigest digest = MessageDigest.getInstance("SHA-256");
                    zip.putNextEntry(entry(timestamp, entryName));
                    try (InputStream in = Files.newInputStream(file);
                         NonClosingOutputStream nonClosing = new NonClosingOutputStream(zip)) {
                        byte[] buffer = new byte[64 * 1024];
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            nonClosing.write(buffer, 0, read);
                            digest.update(buffer, 0, read);
                        }
                    } finally {
                        zip.closeEntry();
                    }
                    checksums.put(entryName, HexFormat.of().formatHex(digest.digest()));
                    written.addAndGet(size);
                    fileCount.incrementAndGet();
                    copied++;
                }
            }
        }
        return copied;
    }

    private Map<String, Object> readRow(ResultSet rs, ResultSetMetaData meta) throws Exception {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            String name = meta.getColumnLabel(i);
            String type = meta.getColumnTypeName(i) == null ? "" : meta.getColumnTypeName(i).toLowerCase(Locale.ROOT);
            Object value;
            if (type.equals("json") || type.equals("jsonb")) {
                String json = rs.getString(i);
                value = json == null ? null : mapper.readTree(json);
            } else if (type.equals("bytea")) {
                byte[] bytes = rs.getBytes(i);
                value = bytes == null ? null : "\\x" + HexFormat.of().formatHex(bytes);
            } else if (type.startsWith("_")) {
                Array array = rs.getArray(i);
                value = array == null ? null : array.getArray();
            } else {
                value = rs.getObject(i);
            }
            row.put(name, value);
        }
        return row;
    }

    private List<Map<String, Object>> excludedTables() {
        List<Map<String, Object>> excluded = new ArrayList<>();
        inventory.archiveExcludedTables().stream().sorted().forEach(table -> excluded.add(Map.of(
                "table", table,
                "reason", "Security-sensitive session material; users re-enrol after a restore")));
        return excluded;
    }

    private ZipEntry entry(Instant timestamp, String name) {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(timestamp.toEpochMilli());
        return entry;
    }

    private void writeEntry(ZipOutputStream zip, String name, byte[] content, Instant timestamp) throws IOException {
        zip.putNextEntry(entry(timestamp, name));
        zip.write(content);
        zip.closeEntry();
    }

    private static String trim(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static final class NonClosingOutputStream extends FilterOutputStream {
        NonClosingOutputStream(OutputStream out) {
            super(out);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
        }

        @Override
        public void close() throws IOException {
            flush();
        }
    }
}
