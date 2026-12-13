package com.empuci.school_mgt_system.modules.media.storage;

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
 * Local-disk storage. Keep the directory OUTSIDE any web root: files are only
 * ever served by the authorized API endpoints. For several app nodes use a shared
 * mount, or add another AssetStorage implementation (for example S3) and mark it @Primary.
 */
@Slf4j
@Component
public class LocalAssetStorage implements AssetStorage {

    /** Safe storage key: segments of alphanumerics/dashes/underscores separated by '/', no dots/traversal. */
    private static final Pattern KEY = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_\\-/]*[A-Za-z0-9]$");

    @Value("${app.assets.storage.directory:data/assets}")
    private String directory;

    private Path base;

    @PostConstruct
    void init() throws IOException {
        base = Paths.get(directory).toAbsolutePath().normalize();
        Files.createDirectories(base);
        try {
            Files.setPosixFilePermissions(base, PosixFilePermissions.fromString("rwx------"));
        } catch (UnsupportedOperationException ignored) {
            // Windows: inherited ACLs apply.
        }
        log.info("School assets are stored privately in {}", base);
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
            throw new UncheckedIOException("Could not store asset", e);
        }
    }

    @Override
    public byte[] read(String storageKey) {
        try {
            return Files.readAllBytes(resolve(storageKey));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read asset", e);
        }
    }

    @Override
    public void delete(String storageKey) {
        try {
            Files.deleteIfExists(resolve(storageKey));
        } catch (IOException e) {
            log.warn("Could not delete asset file {}: {}", storageKey, e.getMessage());
        }
    }

    private Path resolve(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        if (storageKey.contains("..") || storageKey.startsWith("/") || storageKey.endsWith("/") || storageKey.contains("//")) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        if (!KEY.matcher(storageKey).matches()) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        Path resolved = base.resolve(storageKey).normalize();
        if (!resolved.startsWith(base)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return resolved;
    }
}
