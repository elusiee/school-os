package com.empuci.school_mgt_system.common.twofactor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Opaque challenge tokens. Only the SHA-256 hash is stored, so a leaked
 * database cannot be replayed against the login endpoint. The token is not a
 * JWT and therefore can never be accepted by the JWT filters.
 */
public final class TwoFactorTokens {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder URL_ENCODER =
            Base64.getUrlEncoder().withoutPadding();

    private TwoFactorTokens() {
    }

    public static String newChallengeToken() {
        byte[] token = new byte[32]; // 256 bits
        RANDOM.nextBytes(token);
        return URL_ENCODER.encodeToString(token);
    }

    public static String hash(String rawToken) {
        if (rawToken == null) {
            throw new IllegalArgumentException("Challenge token is required");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}
