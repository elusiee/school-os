package com.empuci.school_mgt_system.modules.gate.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

@Component
public class PickupCredentialSecretHasher {

    private static final String ALGORITHM = "HmacSHA256";
    private static final String PURPOSE = "school-os/gate-pickup-credential/v1:";
    private final byte[] key;

    public PickupCredentialSecretHasher(
            @Value("${app.gate.pickup-credential.hmac-key:${app.assessment.candidate-code.hmac-key:}}")
            String hmacKey) {
        this.key = hmacKey == null ? new byte[0] : hmacKey.getBytes(StandardCharsets.UTF_8);
    }

    public String hash(String secret) {
        if (key.length < 32) {
            throw new IllegalStateException("Pickup credential HMAC key must be configured with at least 32 bytes.");
        }
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(key, ALGORITHM));
            return HexFormat.of().formatHex(
                    mac.doFinal((PURPOSE + secret).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Pickup credential protection is unavailable.", exception);
        }
    }

    public boolean matches(String secret, String expectedHash) {
        if (secret == null || expectedHash == null) {
            return false;
        }
        return MessageDigest.isEqual(
                hash(secret).getBytes(StandardCharsets.US_ASCII),
                expectedHash.getBytes(StandardCharsets.US_ASCII));
    }
}
