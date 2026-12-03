package com.empuci.school_mgt_system.common.twofactor;

import org.springframework.stereotype.Component;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM encryption for TOTP secrets.
 *
 * <p>Stored format: {@code v1:<Base64(nonce || ciphertext || tag)>}. The AAD
 * binds a ciphertext to its owning account and authentication domain, so a
 * school-user secret copied into an admin row (or vice versa) cannot be
 * decrypted.
 */
@Component
public class TwoFactorSecretCipher {

    private static final String PREFIX = "v1:";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_BYTES = 32;

    private final SecretKeySpec key;
    private final boolean persistentKeyConfigured;
    private final SecureRandom random = new SecureRandom();

    public TwoFactorSecretCipher(TwoFactorProperties properties) {
        this.persistentKeyConfigured = properties.getEncryptionKey() != null
                && !properties.getEncryptionKey().isBlank();
        this.key = new SecretKeySpec(resolveKey(properties), "AES");
    }

    public boolean hasPersistentKeyConfigured() {
        return persistentKeyConfigured;
    }

    private byte[] resolveKey(TwoFactorProperties properties) {
        String configured = properties.getEncryptionKey();

        if (configured == null || configured.isBlank()) {
            if (properties.isEnabled()) {
                throw new IllegalStateException(
                        "TWO_FACTOR_ENCRYPTION_KEY is required when two-factor authentication is enabled. "
                                + "Generate one with the PowerShell command in extras/docs/2FA-DEPLOYMENT.md");
            }
            // The feature is off: keep a transient key so beans can still be created.
            byte[] ephemeral = new byte[KEY_BYTES];
            random.nextBytes(ephemeral);
            return ephemeral;
        }

        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(configured.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(
                    "app.security.2fa.encryption-key must be valid Base64", ex);
        }

        if (decoded.length != KEY_BYTES) {
            throw new IllegalStateException(
                    "app.security.2fa.encryption-key must decode to exactly 32 bytes (256 bits), got "
                            + decoded.length + " bytes");
        }
        return decoded;
    }

    public String encrypt(String plaintext, String aad) {
        if (plaintext == null) {
            throw new IllegalArgumentException("Value to encrypt is required");
        }
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            if (aad != null) {
                cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            }
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            byte[] payload = new byte[nonce.length + ciphertext.length];
            System.arraycopy(nonce, 0, payload, 0, nonce.length);
            System.arraycopy(ciphertext, 0, payload, nonce.length, ciphertext.length);

            return PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to encrypt two-factor secret", ex);
        }
    }

    public String decrypt(String stored, String aad) {
        if (stored == null || !stored.startsWith(PREFIX)) {
            throw new IllegalStateException("Stored two-factor secret is not encrypted");
        }
        try {
            byte[] payload = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            if (payload.length <= NONCE_BYTES) {
                throw new IllegalStateException("Stored two-factor secret is truncated");
            }

            byte[] nonce = new byte[NONCE_BYTES];
            System.arraycopy(payload, 0, nonce, 0, NONCE_BYTES);
            int ciphertextLength = payload.length - NONCE_BYTES;
            byte[] ciphertext = new byte[ciphertextLength];
            System.arraycopy(payload, NONCE_BYTES, ciphertext, 0, ciphertextLength);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            if (aad != null) {
                cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            }
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (AEADBadTagException ex) {
            // Wrong key, wrong AAD or tampered payload: never return partial plaintext.
            throw new IllegalStateException("Two-factor secret could not be verified", ex);
        } catch (IllegalArgumentException | GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to decrypt two-factor secret", ex);
        }
    }
}
