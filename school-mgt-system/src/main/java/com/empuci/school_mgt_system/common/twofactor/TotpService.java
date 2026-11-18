package com.empuci.school_mgt_system.common.twofactor;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import java.util.OptionalLong;

/**
 * RFC 6238 TOTP: HMAC-SHA1, configurable digits and period.
 *
 * <p>Secrets are generated at 160 bits and encoded as unpadded RFC 4648
 * Base32 so Google Authenticator can import them.
 */
@Component
public class TotpService {

    private static final char[] BASE32_ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();
    private static final String HMAC_ALGORITHM = "HmacSHA1";
    private static final int SECRET_BYTES = 20; // 160 bits

    private final SecureRandom random = new SecureRandom();
    private final TwoFactorProperties properties;

    public TotpService(TwoFactorProperties properties) {
        this.properties = properties;
    }

    /** Generates a new 160-bit secret, Base32-encoded without padding. */
    public String generateSecret() {
        byte[] secret = new byte[SECRET_BYTES];
        random.nextBytes(secret);
        return encodeBase32(secret);
    }

    /** Builds the Google Authenticator provisioning URI. */
    public String provisioningUri(String accountName, String secretBase32) {
        String issuer = properties.getIssuer();
        String label = encodeUriComponent(issuer) + ":" + encodeUriComponent(accountName);
        return "otpauth://totp/" + label
                + "?secret=" + secretBase32
                + "&issuer=" + encodeUriComponent(issuer)
                + "&algorithm=SHA1"
                + "&digits=" + properties.getDigits()
                + "&period=" + properties.getPeriodSeconds();
    }

    /** Current time step for the configured period. */
    public long currentStep() {
        return stepAt(Instant.now());
    }

    public long stepAt(Instant instant) {
        int period = Math.max(1, properties.getPeriodSeconds());
        return Math.floorDiv(instant.getEpochSecond(), period);
    }

    /**
     * Verifies a code against the current time, accepting the configured
     * drift window. Returns the accepted time step, or empty when the code is
     * absent, malformed, or already used.
     *
     * @throws IllegalArgumentException when the Base32 secret is invalid
     */
    public OptionalLong verify(String secretBase32, String code, Long lastAcceptedStep) {
        return verifyAt(secretBase32, code, currentStep(), lastAcceptedStep);
    }

    /**
     * Step-explicit variant used by tests and by services that need a stable
     * "now" across multiple operations.
     */
    public OptionalLong verifyAt(String secretBase32, String code, long currentStep,
                                 Long lastAcceptedStep) {
        String candidate = normalizeCode(code);
        if (candidate == null) {
            return OptionalLong.empty();
        }

        byte[] key = decodeBase32(secretBase32);
        int window = Math.max(0, properties.getWindow());
        long accepted = Long.MIN_VALUE;
        long start = Math.max(0, currentStep - window);
        long end = currentStep + window;

        for (long step = start; step <= end; step++) {
            if (lastAcceptedStep != null && step <= lastAcceptedStep) {
                continue;
            }
            String expected = codeForStep(key, step);
            if (constantTimeEquals(expected, candidate) && step > accepted) {
                accepted = step;
            }
        }

        return accepted == Long.MIN_VALUE ? OptionalLong.empty() : OptionalLong.of(accepted);
    }

    /** Generates the code for an explicit step. Useful for tests and diagnostics. */
    public String codeForStep(String secretBase32, long step) {
        return codeForStep(decodeBase32(secretBase32), step);
    }

    private String codeForStep(byte[] key, long step) {
        int digits = Math.min(9, Math.max(6, properties.getDigits()));

        byte[] counter = new byte[8];
        long value = step;
        for (int i = 7; i >= 0; i--) {
            counter[i] = (byte) (value & 0xff);
            value >>>= 8;
        }

        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));
            byte[] hash = mac.doFinal(counter);

            int offset = hash[hash.length - 1] & 0x0f;
            int binary = ((hash[offset] & 0x7f) << 24)
                    | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8)
                    | (hash[offset + 3] & 0xff);

            int code = binary % (int) Math.pow(10, digits);
            return String.format("%0" + digits + "d", code);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to compute TOTP code", ex);
        }
    }

    private String normalizeCode(String code) {
        if (code == null) {
            return null;
        }
        String trimmed = code.trim().replace(" ", "").replace("-", "");
        int digits = Math.min(9, Math.max(6, properties.getDigits()));
        if (trimmed.length() != digits || !trimmed.chars().allMatch(Character::isDigit)) {
            return null;
        }
        return trimmed;
    }

    private static boolean constantTimeEquals(String expected, String candidate) {
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.US_ASCII),
                candidate.getBytes(StandardCharsets.US_ASCII));
    }

    /** RFC 4648 Base32 decoder. Case-insensitive; ignores padding, spaces and hyphens. */
    public static byte[] decodeBase32(String secret) {
        if (secret == null) {
            throw new IllegalArgumentException("TOTP secret is missing");
        }
        String normalized = secret.trim()
                .replace(" ", "")
                .replace("-", "")
                .replace("=", "")
                .toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("TOTP secret is missing");
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int buffer = 0;
        int bitsLeft = 0;

        for (int i = 0; i < normalized.length(); i++) {
            int value = base32Value(normalized.charAt(i));
            if (value < 0) {
                throw new IllegalArgumentException("TOTP secret is not valid Base32");
            }
            buffer = (buffer << 5) | value;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                bitsLeft -= 8;
                output.write((buffer >> bitsLeft) & 0xff);
            }
        }

        // A well-formed encoding has fewer than 8 leftover bits, all zero.
        if (bitsLeft > 0 && (buffer & ((1 << bitsLeft) - 1)) != 0) {
            throw new IllegalArgumentException("TOTP secret is not valid Base32");
        }

        return output.toByteArray();
    }

    /** RFC 4648 Base32 encoder without padding. */
    public static String encodeBase32(byte[] data) {
        if (data == null) {
            throw new IllegalArgumentException("Data is required");
        }
        StringBuilder result = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;

        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xff);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                bitsLeft -= 5;
                result.append(BASE32_ALPHABET[(buffer >> bitsLeft) & 0x1f]);
            }
        }

        if (bitsLeft > 0) {
            result.append(BASE32_ALPHABET[(buffer << (5 - bitsLeft)) & 0x1f]);
        }

        return result.toString();
    }

    private static int base32Value(char value) {
        if (value >= 'A' && value <= 'Z') {
            return value - 'A';
        }
        if (value >= '2' && value <= '7') {
            return 26 + (value - '2');
        }
        return -1;
    }

    private static String encodeUriComponent(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
