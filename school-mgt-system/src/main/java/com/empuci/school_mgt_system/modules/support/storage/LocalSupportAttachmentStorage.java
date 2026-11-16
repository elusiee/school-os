package com.empuci.school_mgt_system.modules.support.storage;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.regex.Pattern;

/**
 * Local-disk implementation (development / single-node). The directory must
 * sit OUTSIDE any web root; files are never served from it directly, only
 * through the authorized download endpoints. For multi-node production,
 * mount shared storage at the configured path or add another implementation
 * of {@link SupportAttachmentStorage} (for example S3) and mark it @Primary.
 */
@Slf4j
@Component
public class LocalSupportAttachmentStorage implements SupportAttachmentStorage {

    /** {orgId}/{ticketId}/{random}: only hex digits and dashes; no dots, no traversal. */
    private static final Pattern KEY = Pattern.compile(
            "^[0-9a-f\\-]{36}/[0-9a-f\\-]{36}/[0-9a-f\\-]{36}$");

    @Value("${app.support.storage.directory:data/support-attachments}")
    private String directory;

    private Path base;

    @PostConstruct
    void init() throws IOException {
        base = Paths.get(directory).toAbsolutePath().normalize();
        Files.createDirectories(base);
        try {
            Files.setPosixFilePermissions(base, PosixFilePermissions.fromString("rwx------"));
        } catch (UnsupportedOperationException ignored) {
            // Windows: rely on the directory's inherited ACLs.
        }
        log.info("Support attachments are stored privately in {}", base);
    }

    @Override
    public void store(String storageKey, byte[] content) {
        Path target = resolve(storageKey);
        try {
            Files.createDirectories(target.getParent());
            Path temp = Files.createTempFile(target.getParent(), "upload-", ".tmp");
            try {
                Files.write(temp, content);
                try {
                    Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, target);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store attachment", e);
        }
    }

    @Override
    public byte[] read(String storageKey) {
        try {
            return Files.readAllBytes(resolve(storageKey));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read attachment", e);
        }
    }

    @Override
    public void delete(String storageKey) {
        try {
            Files.deleteIfExists(resolve(storageKey));
        } catch (IOException e) {
            log.warn("Could not delete orphaned attachment file {}: {}", storageKey, e.getMessage());
        }
    }

    private Path resolve(String storageKey) {
        if (storageKey == null || !KEY.matcher(storageKey).matches()) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        Path resolved = base.resolve(storageKey).normalize();
        if (!resolved.startsWith(base)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return resolved;
    }
}
