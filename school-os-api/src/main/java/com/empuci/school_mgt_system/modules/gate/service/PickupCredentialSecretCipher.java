package com.empuci.school_mgt_system.modules.gate.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

@Component
public class PickupCredentialSecretCipher {

    private static final String PREFIX = "v1:";
    private static final String KEY_DERIVATION_PURPOSE = "school-os/gate-pickup-credential-encryption/v1";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private final byte[] rootKey;
    private final SecureRandom random = new SecureRandom();

    public PickupCredentialSecretCipher(
            @Value("${app.gate.pickup-credential.hmac-key:${app.assessment.candidate-code.hmac-key:}}")
            String configuredKey) {
        this.rootKey = configuredKey == null ? new byte[0] : configuredKey.getBytes(StandardCharsets.UTF_8);
    }

    public String encrypt(String plaintext, String associatedData) {
        if (plaintext == null || associatedData == null) {
            throw new IllegalArgumentException("Pickup credential secret and associated data are required");
        }
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey(), new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[nonce.length + ciphertext.length];
            System.arraycopy(nonce, 0, payload, 0, nonce.length);
            System.arraycopy(ciphertext, 0, payload, nonce.length, ciphertext.length);
            return PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Pickup credential encryption is unavailable", ex);
        }
    }

    public String decrypt(String encrypted, String associatedData) {
        if (encrypted == null || !encrypted.startsWith(PREFIX) || associatedData == null) {
            throw new IllegalStateException("Stored pickup credential secret is unavailable");
        }
        try {
            byte[] payload = Base64.getDecoder().decode(encrypted.substring(PREFIX.length()));
            if (payload.length <= NONCE_BYTES) {
                throw new IllegalStateException("Stored pickup credential secret is truncated");
            }
            byte[] nonce = new byte[NONCE_BYTES];
            byte[] ciphertext = new byte[payload.length - NONCE_BYTES];
            System.arraycopy(payload, 0, nonce, 0, nonce.length);
            System.arraycopy(payload, nonce.length, ciphertext, 0, ciphertext.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException("Pickup credential secret could not be verified", ex);
        }
    }

    public static String associatedData(
            UUID organizationId, UUID branchId, UUID authorizationId, String credentialId) {
        if (organizationId == null || branchId == null || authorizationId == null
                || credentialId == null || credentialId.isBlank()) {
            throw new IllegalArgumentException("Pickup credential scope is incomplete");
        }
        return "pickup-credential:" + organizationId + ":" + branchId + ":" + authorizationId + ":" + credentialId;
    }

    private SecretKeySpec encryptionKey() throws GeneralSecurityException {
        if (rootKey.length < 32) {
            throw new IllegalStateException("Pickup credential HMAC key must be configured with at least 32 bytes.");
        }
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(rootKey, "HmacSHA256"));
        return new SecretKeySpec(mac.doFinal(KEY_DERIVATION_PURPOSE.getBytes(StandardCharsets.UTF_8)), "AES");
    }
}
