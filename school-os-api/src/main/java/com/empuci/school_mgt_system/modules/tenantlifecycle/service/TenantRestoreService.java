package com.empuci.school_mgt_system.modules.tenantlifecycle.service;

import com.empuci.school_mgt_system.modules.admin.entity.TenantExport;
import com.empuci.school_mgt_system.modules.admin.entity.TenantTombstone;
import com.empuci.school_mgt_system.modules.admin.repository.TenantExportRepository;
import com.empuci.school_mgt_system.modules.admin.repository.TenantTombstoneRepository;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.modules.tenantlifecycle.config.TenantLifecycleProperties;
import com.empuci.school_mgt_system.modules.tenantlifecycle.inventory.TenantDataInventory;
import com.empuci.school_mgt_system.modules.tenantlifecycle.inventory.TenantDataInventory.TablePlan;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Recreates a school from an archive produced by {@link TenantExportService}.
 *
 * <p>The original organization id is reused whenever it is free, so every foreign key in the
 * archive can be inserted verbatim and users' links keep working. Only the slug may change, and
 * only when someone else has claimed it. The whole database insertion runs in one transaction;
 * files are copied back after the commit.</p>
 */
@Slf4j
@Service
public class TenantRestoreService {

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^[a-z_][a-z0-9_]*$");

    private final DataSource schoolDataSource;
    private final TenantDataInventory inventory;
    private final TenantArchiveStore store;
    private final TenantExportRepository exports;
    private final TenantTombstoneRepository tombstones;
    private final TenantLifecycleProperties properties;
    private final PlatformAuditLogService platformAudit;
    private final ObjectMapper mapper = new ObjectMapper();
    private final String assetsDirectory;
    private final String supportDirectory;

    public TenantRestoreService(
            @Qualifier("schoolDataSource") DataSource schoolDataSource,
            TenantDataInventory inventory,
            TenantArchiveStore store,
            TenantExportRepository exports,
            TenantTombstoneRepository tombstones,
            TenantLifecycleProperties properties,
            PlatformAuditLogService platformAudit,
            @Value("${app.assets.storage.directory:data/assets}") String assetsDirectory,
            @Value("${app.support.storage.directory:data/support-attachments}") String supportDirectory) {
        this.schoolDataSource = schoolDataSource;
        this.inventory = inventory;
        this.store = store;
        this.exports = exports;
        this.tombstones = tombstones;
        this.properties = properties;
        this.platformAudit = platformAudit;
        this.assetsDirectory = assetsDirectory;
        this.supportDirectory = supportDirectory;
    }

    public record RestoreResult(UUID organizationId, String slug, String name, int tablesRestored,
                                long rowsRestored, long filesRestored, Instant restoredAt,
                                List<String> warnings) {
    }

    /** Restores a platform-held archive by id. */
    public RestoreResult restore(UUID exportId, String confirmedSlug, String actorKind,
                                 UUID actorId, String actorEmail) {
        TenantExport export = exports.findById(exportId)
                .orElseThrow(() -> new IllegalStateException("Archive not found"));
        if (!export.isReady()) {
            throw new IllegalStateException("Archive is not READY");
        }
        if (export.getStoragePath() == null || !store.exists(export.getStoragePath())) {
            throw new IllegalStateException("Archive file is missing");
        }

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("tenant-restore-");
            try (InputStream in = store.open(export.getStoragePath(), export.isEncrypted())) {
                extract(in, tempDir);
            }
            Path source = tempDir;
            RestoreResult result = importFrom(source, confirmedSlug, actorKind, actorId, actorEmail);
            markTombstoneRestored(result.organizationId(), result.restoredAt());
            platformAudit.record(actorId, result.organizationId(), null, "ORGANIZATION_RESTORED",
                    "ORGANIZATION", result.organizationId(),
                    "School restored from platform archive " + exportId,
                    null, null, Map.of("archiveExportId", exportId.toString(),
                            "slug", result.slug(), "tables", result.tablesRestored(),
                            "rows", result.rowsRestored()));
            return result;
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the archive: " + e.getMessage(), e);
        } finally {
            deleteTree(tempDir);
        }
    }

    /** Imports a ZIP the owner or an administrator downloaded earlier. Always plaintext. */
    public RestoreResult importArchive(Path uploadedZip, String confirmedSlug, String actorKind,
                                       UUID actorId, String actorEmail) {
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("tenant-import-");
            try (InputStream in = Files.newInputStream(uploadedZip)) {
                extract(in, tempDir);
            }
            RestoreResult result = importFrom(tempDir, confirmedSlug, actorKind, actorId, actorEmail);
            markTombstoneRestored(result.organizationId(), result.restoredAt());
            platformAudit.record(actorId, result.organizationId(), null, "ORGANIZATION_IMPORTED",
                    "ORGANIZATION", result.organizationId(),
                    "School restored from an uploaded archive",
                    null, null, Map.of("slug", result.slug(),
                            "tables", result.tablesRestored(), "rows", result.rowsRestored()));
            return result;
        } catch (IOException e) {
            throw new IllegalStateException("Could not read the uploaded archive: " + e.getMessage(), e);
        } finally {
            deleteTree(tempDir);
        }
    }

    private RestoreResult importFrom(Path root, String confirmedSlug, String actorKind,
                                     UUID actorId, String actorEmail) throws IOException {
        JsonNode manifest = readJson(root.resolve("manifest.json"));
        if (manifest == null || !TenantExportService.FORMAT.equals(manifest.path("format").asText())) {
            throw new IllegalStateException("Not a tenant archive");
        }
        int version = manifest.path("formatVersion").asInt(0);
        if (version < 1 || version > TenantExportService.FORMAT_VERSION) {
            throw new IllegalStateException("Unsupported archive format version " + version);
        }

        UUID organizationId = UUID.fromString(manifest.path("organization").path("id").asText());
        String archiveSlug = manifest.path("organization").path("slug").asText();
        String archiveName = manifest.path("organization").path("name").asText();
        if (confirmedSlug != null && !confirmedSlug.isBlank()
                && !confirmedSlug.equalsIgnoreCase(archiveSlug)) {
            throw new IllegalStateException("The confirmation does not match the archive's school");
        }

        verifyChecksums(root);

        ObjectNode organizationRow = readSingleRow(root.resolve("data").resolve("organizations.ndjson"));
        if (organizationRow == null) {
            throw new IllegalStateException("Archive does not contain the organization row");
        }

        List<String> warnings = new ArrayList<>();
        Instant restoredAt = Instant.now();
        String slug;
        long rowsRestored = 0;
        int tablesRestored = 0;

        try (Connection connection = schoolDataSource.getConnection()) {
            boolean autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                lock(connection, organizationId);

                if (exists(connection, "SELECT 1 FROM organizations WHERE id = ?", organizationId)) {
                    throw new IllegalStateException("A school with this id already exists");
                }
                slug = freeSlug(connection, archiveSlug, organizationId);

                JsonNode defaultBranch = organizationRow.get("default_branch_id");
                organizationRow.put("slug", slug);
                organizationRow.put("lifecycle_status", "ACTIVE");
                organizationRow.putNull("deletion_requested_at");
                organizationRow.putNull("deletion_scheduled_for");
                organizationRow.putNull("deletion_requested_by");
                organizationRow.putNull("deletion_reason");
                // branches do not exist yet, so the forward reference must be filled in later.
                organizationRow.putNull("default_branch_id");
                insertRow(connection, "organizations", organizationRow.toString());
                rowsRestored++;

                for (TablePlan plan : inventory.tablesInInsertOrder()) {
                    if (!plan.archived()) continue;
                    if (!SAFE_IDENTIFIER.matcher(plan.table()).matches()) {
                        throw new IllegalStateException("Unsafe table name in archive");
                    }
                    Path ndjson = root.resolve("data").resolve(plan.table() + ".ndjson");
                    if (!Files.isRegularFile(ndjson)) {
                        warnings.add("Missing table file: " + plan.table());
                        continue;
                    }
                    long inserted = insertRows(connection, plan.table(), ndjson);
                    rowsRestored += inserted;
                    tablesRestored++;
                }

                if (defaultBranch != null && !defaultBranch.isNull()) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "UPDATE organizations SET default_branch_id = ?::uuid WHERE id = ?")) {
                        statement.setString(1, defaultBranch.asText());
                        statement.setObject(2, organizationId);
                        statement.executeUpdate();
                    } catch (SQLException e) {
                        warnings.add("Default branch could not be relinked: " + e.getMessage());
                    }
                }

                connection.commit();
            } catch (Exception e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(autoCommit);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Restore failed: " + e.getMessage(), e);
        }

        long files = copyFiles(root, "assets", assetsDirectory)
                + copyFiles(root, "support", supportDirectory);

        log.info("Restored organization {} as {} ({} tables, {} rows, {} files)",
                organizationId, slug, tablesRestored, rowsRestored, files);
        return new RestoreResult(organizationId, slug, archiveName, tablesRestored, rowsRestored,
                files, restoredAt, warnings);
    }

    private void verifyChecksums(Path root) throws IOException {
        Path checksumFile = root.resolve("checksums.sha256");
        if (!Files.isRegularFile(checksumFile)) {
            throw new IllegalStateException("Archive has no checksum file");
        }
        List<String> lines = Files.readAllLines(checksumFile, StandardCharsets.UTF_8);
        for (String line : lines) {
            if (line.isBlank()) continue;
            int split = line.indexOf("  ");
            if (split < 0) continue;
            String expected = line.substring(0, split).trim();
            String name = line.substring(split + 2).trim();
            Path file = root.resolve(name).normalize();
            if (!file.startsWith(root) || !Files.isRegularFile(file)) {
                throw new IllegalStateException("Archive entry is missing: " + name);
            }
            String actual = sha256(file);
            if (!actual.equalsIgnoreCase(expected)) {
                throw new IllegalStateException("Archive entry is corrupt: " + name);
            }
        }
    }

    private void extract(java.io.InputStream in, Path root) throws IOException {
        long total = 0;
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(in))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (name.contains("..") || name.startsWith("/") || name.startsWith("\\")) {
                    throw new IOException("Unsafe archive entry: " + name);
                }
                Path target = root.resolve(name).normalize();
                if (!target.startsWith(root)) {
                    throw new IOException("Unsafe archive entry: " + name);
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                    continue;
                }
                Files.createDirectories(target.getParent());
                try (OutputStream out = Files.newOutputStream(target)) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = zip.read(buffer)) != -1) {
                        total += read;
                        if (total > properties.getMaxArchiveBytes()) {
                            throw new IOException("Archive exceeds the configured size limit");
                        }
                        out.write(buffer, 0, read);
                    }
                }
            }
        }
    }

    private long insertRows(Connection connection, String table, Path file) throws IOException, SQLException {
        long inserted = 0;
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                insertRow(connection, table, line);
                inserted++;
            }
        }
        return inserted;
    }

    private void insertRow(Connection connection, String table, String json) throws SQLException {
        Matcher tableMatcher = SAFE_IDENTIFIER.matcher(table);
        if (!tableMatcher.matches()) {
            throw new IllegalStateException("Unsafe table name: " + table);
        }
        // Use only the matched text so the validated identifier is what reaches the SQL string.
        String safeTable = tableMatcher.group();
        String sql = "INSERT INTO " + safeTable + " SELECT * FROM jsonb_populate_record(NULL::"
                + safeTable + ", ?::jsonb)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, json);
            // nosemgrep: java.lang.security.audit.formatted-sql-string.formatted-sql-string
            statement.executeUpdate();
        }
    }

    private String freeSlug(Connection connection, String requested, UUID organizationId) throws SQLException {
        String candidate = requested;
        boolean reservedByAnother = tombstones
                .findFirstBySlugIgnoreCaseAndRestoredAtIsNull(candidate)
                .filter(tombstone -> !tombstone.getOrganizationId().equals(organizationId))
                .isPresent();
        if (!taken(connection, candidate) && !reservedByAnother) {
            return candidate;
        }
        int suffix = 1;
        while (true) {
            String next = suffix == 1 ? requested + "-restored" : requested + "-restored-" + suffix;
            boolean reserved = tombstones
                    .findFirstBySlugIgnoreCaseAndRestoredAtIsNull(next)
                    .filter(tombstone -> !tombstone.getOrganizationId().equals(organizationId))
                    .isPresent();
            if (!taken(connection, next) && !reserved) {
                return next;
            }
            suffix++;
            if (suffix > 1000) {
                throw new IllegalStateException("Could not find a free school address");
            }
        }
    }

    private boolean taken(Connection connection, String slug) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM organizations WHERE lower(slug) = lower(?)")) {
            statement.setString(1, slug);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next();
            }
        }
    }

    private boolean exists(Connection connection, String sql, UUID id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, id);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void lock(Connection connection, UUID organizationId) throws SQLException {
        long key = organizationId.getMostSignificantBits() ^ organizationId.getLeastSignificantBits();
        try (PreparedStatement statement = connection.prepareStatement("SELECT pg_advisory_xact_lock(?)")) {
            statement.setLong(1, key);
            statement.execute();
        }
    }

    private long copyFiles(Path root, String bucket, String directory) {
        Path source = root.resolve("files").resolve(bucket);
        if (!Files.isDirectory(source)) return 0;
        Path base = Paths.get(directory).toAbsolutePath().normalize();
        try {
            Files.createDirectories(base);
        } catch (IOException e) {
            log.warn("Could not create storage directory {}: {}", base, e.getMessage());
            return 0;
        }
        long copied = 0;
        try (java.util.stream.Stream<Path> walk = Files.walk(source)) {
            List<Path> files = walk.filter(Files::isRegularFile).toList();
            for (Path file : files) {
                Path relative = source.relativize(file);
                Path target = base.resolve(relative).normalize();
                if (!target.startsWith(base)) continue;
                try {
                    Files.createDirectories(target.getParent());
                    Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
                    copied++;
                } catch (IOException e) {
                    log.warn("Could not restore file {}: {}", target, e.getMessage());
                }
            }
        } catch (IOException e) {
            log.warn("Could not walk archive files for {}: {}", bucket, e.getMessage());
        }
        return copied;
    }

    private void markTombstoneRestored(UUID organizationId, Instant restoredAt) {
        tombstones.findFirstByOrganizationIdAndRestoredAtIsNull(organizationId).ifPresent(tombstone -> {
            tombstone.setRestoredAt(restoredAt);
            tombstone.setRestoredOrganizationId(organizationId);
            tombstones.save(tombstone);
        });
    }

    private ObjectNode readSingleRow(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return null;
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line = reader.readLine();
            if (line == null || line.isBlank()) return null;
            return (ObjectNode) mapper.readTree(line);
        }
    }

    private JsonNode readJson(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return null;
        return mapper.readTree(Files.readAllBytes(file));
    }

    private String sha256(Path file) throws IOException {
        try (DigestInputStream in = new DigestInputStream(
                Files.newInputStream(file), MessageDigest.getInstance("SHA-256"))) {
            byte[] buffer = new byte[64 * 1024];
            while (in.read(buffer) != -1) {
                // digest updates itself
            }
            return HexFormat.of().formatHex(in.getMessageDigest().digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    private void deleteTree(Path directory) {
        if (directory == null || !Files.exists(directory)) return;
        try (java.util.stream.Stream<Path> walk = Files.walk(directory)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // best effort
                }
            });
        } catch (IOException ignored) {
            // best effort
        }
    }
}
