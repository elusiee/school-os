package com.empuci.school_mgt_system.modules.tenantlifecycle.service;

import com.empuci.school_mgt_system.modules.tenantlifecycle.config.TenantLifecycleProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Private on-disk home for export archives.
 *
 * <p>File names are server-generated and validated before use, so a path stored in the database
 * can never escape the archive directory. Reads go through the cipher when encryption is on.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TenantArchiveStore {

    private static final Pattern SAFE_NAME = Pattern.compile("^[A-Za-z0-9._-]+$");

    private final TenantLifecycleProperties properties;
    private final TenantArchiveCipher cipher;

    private Path base;

    @PostConstruct
    void init() throws IOException {
        base = Paths.get(properties.getArchiveDirectory()).toAbsolutePath().normalize();
        Files.createDirectories(base);
        try {
            Files.setPosixFilePermissions(base, PosixFilePermissions.fromString("rwx------"));
        } catch (UnsupportedOperationException ignored) {
            // Windows: inherited ACLs apply.
        }
        log.info("Tenant archives are stored privately in {}", base);
    }

    public Path base() {
        return base;
    }

    public String fileName(UUID exportId, boolean encrypted) {
        return "tenant-" + exportId + (encrypted ? ".zip.enc" : ".zip");
    }

    public Path resolve(String storedName) {
        if (storedName == null || !SAFE_NAME.matcher(storedName).matches()) {
            throw new IllegalArgumentException("Invalid archive file name");
        }
        Path resolved = base.resolve(storedName).normalize();
        if (!resolved.startsWith(base)) {
            throw new IllegalArgumentException("Invalid archive path");
        }
        return resolved;
    }

    public Path newTempFile() throws IOException {
        return Files.createTempFile(base, "export-", ".tmp");
    }

    /** Copies a finished plaintext zip into its final location, encrypting it when configured. */
    public void materialise(Path plaintext, Path target, boolean encrypted) throws IOException {
        if (encrypted) {
            try (InputStream in = Files.newInputStream(plaintext);
                 OutputStream raw = Files.newOutputStream(target,
                         StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                 OutputStream out = cipher.encrypt(raw)) {
                in.transferTo(out);
            } finally {
                Files.deleteIfExists(plaintext);
            }
        } else {
            try {
                Files.move(plaintext, target, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(plaintext, target, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        try {
            Files.setPosixFilePermissions(target, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException ignored) {
            // Windows.
        }
    }

    /** Opens a stored archive for download or restore. */
    public InputStream open(String storedName, boolean encrypted) throws IOException {
        InputStream raw = Files.newInputStream(resolve(storedName));
        return encrypted ? cipher.decrypt(raw) : raw;
    }

    public void deleteQuietly(String storedName) {
        if (storedName == null) return;
        try {
            Files.deleteIfExists(resolve(storedName));
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Could not delete tenant archive {}: {}", storedName, e.getMessage());
        }
    }

    public boolean exists(String storedName) {
        return storedName != null && Files.isRegularFile(resolve(storedName));
    }

    public long size(String storedName) {
        try {
            return Files.size(resolve(storedName));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public String sha256(Path file) {
        try (InputStream in = Files.newInputStream(file);
             DigestInputStream digest = new DigestInputStream(
                     in, MessageDigest.getInstance("SHA-256"))) {
            byte[] buffer = new byte[64 * 1024];
            while (digest.read(buffer) != -1) {
                // digest updates itself
            }
            return HexFormat.of().formatHex(digest.getMessageDigest().digest());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    public OutputStream openEncryptedOutput(Path target) throws IOException {
        OutputStream raw = Files.newOutputStream(target,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        return cipher.encrypt(raw);
    }
}
