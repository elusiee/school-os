package com.empuci.school_mgt_system.common.twofactor;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * Generates and verifies single-use recovery codes.
 *
 * <p>Codes use an unambiguous 32-character alphabet (no I, O, 0 or 1). Each
 * code is stored as {@code SHA-256(salt || normalized code)} with its own
 * random salt; plaintext codes are never persisted.
 */
@Component
public class RecoveryCodeService {

    private static final char[] ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final int CODE_LENGTH = 10;
    private static final int GROUP_LENGTH = 5;
    private static final int SALT_BYTES = 16;

    private final SecureRandom random = new SecureRandom();

    public List<String> generate(int count) {
        List<String> codes = new ArrayList<>(Math.max(0, count));
        for (int i = 0; i < count; i++) {
            StringBuilder raw = new StringBuilder(CODE_LENGTH);
            for (int j = 0; j < CODE_LENGTH; j++) {
                raw.append(ALPHABET[random.nextInt(ALPHABET.length)]);
            }
            codes.add(raw.substring(0, GROUP_LENGTH) + "-" + raw.substring(GROUP_LENGTH));
        }
        return codes;
    }

    public String newSalt() {
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    /** Uppercases and removes separators so users can type codes loosely. */
    public String normalize(String code) {
        if (code == null) {
            return "";
        }
        return code.replace("-", "")
                .replace(" ", "")
                .trim()
                .toUpperCase(Locale.ROOT);
    }

    public String hash(String code, String salt) {
        String normalized = normalize(code);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(Base64.getDecoder().decode(salt));
            digest.update(normalized.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    public boolean matches(String code, String salt, String expectedHash) {
        if (salt == null || expectedHash == null) {
            return false;
        }
        String actual = hash(code, salt);
        return MessageDigest.isEqual(
                actual.getBytes(StandardCharsets.US_ASCII),
                expectedHash.getBytes(StandardCharsets.US_ASCII));
    }

    /** True when the input looks like a recovery code rather than an OTP. */
    public boolean looksLikeRecoveryCode(String value) {
        String normalized = normalize(value);
        if (normalized.length() != CODE_LENGTH) {
            return false;
        }
        for (int i = 0; i < normalized.length(); i++) {
            if (indexOf(normalized.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }

    private static int indexOf(char value) {
        for (int i = 0; i < ALPHABET.length; i++) {
            if (ALPHABET[i] == value) {
                return i;
            }
        }
        return -1;
    }
}
