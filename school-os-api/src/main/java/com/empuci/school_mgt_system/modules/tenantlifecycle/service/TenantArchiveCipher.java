package com.empuci.school_mgt_system.modules.tenantlifecycle.service;

import com.empuci.school_mgt_system.modules.tenantlifecycle.config.TenantLifecycleProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM wrapper for archives at rest.
 *
 * <p>Archives contain password hashes, so they are encrypted with a dedicated key, never the key
 * used for 2FA secrets. The layout is {@code "ATA1" || 12-byte IV || ciphertext+tag}. When no key
 * is configured (development), the store runs unencrypted and logs a warning once.</p>
 */
@Slf4j
@Component
public class TenantArchiveCipher {

    private static final byte[] MAGIC = {'A', 'T', 'A', '1'};
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public TenantArchiveCipher(TenantLifecycleProperties properties) {
        String configured = properties.getArchiveKey();
        if (configured == null || configured.isBlank()) {
            this.key = null;
            log.warn("app.deletion.archive-key is not set: tenant archives will be stored unencrypted. " +
                    "Set DELETION_ARCHIVE_KEY to a Base64-encoded 32-byte key before using this in production.");
        } else {
            byte[] raw = Base64.getDecoder().decode(configured.trim());
            if (raw.length != 32) {
                throw new IllegalStateException(
                        "app.deletion.archive-key must decode to 32 bytes (AES-256)");
            }
            this.key = new SecretKeySpec(raw, "AES");
        }
    }

    public boolean enabled() {
        return key != null;
    }

    public OutputStream encrypt(OutputStream out) throws IOException {
        if (key == null) return out;
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            out.write(MAGIC);
            out.write(iv);
            return new CipherOutputStream(out, cipher);
        } catch (GeneralSecurityException e) {
            throw new IOException("Could not initialise archive encryption", e);
        }
    }

    public InputStream decrypt(InputStream in) throws IOException {
        if (key == null) return in;
        try {
            byte[] magic = in.readNBytes(MAGIC.length);
            if (!java.util.Arrays.equals(magic, MAGIC)) {
                throw new IOException("Not an encrypted tenant archive");
            }
            byte[] iv = in.readNBytes(IV_BYTES);
            if (iv.length != IV_BYTES) {
                throw new IOException("Truncated tenant archive header");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            return new CipherInputStream(in, cipher);
        } catch (GeneralSecurityException e) {
            throw new IOException("Could not initialise archive decryption", e);
        }
    }
}
