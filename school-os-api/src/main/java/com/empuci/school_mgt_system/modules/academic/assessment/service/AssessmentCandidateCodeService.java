package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidateCodeFormat;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class AssessmentCandidateCodeService {

    private static final char[] ALPHANUMERIC = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray();
    private static final char[] NUMERIC = "0123456789".toCharArray();
    private static final Pattern LEGACY_CODE = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final String hmacKey;

    public AssessmentCandidateCodeService(
            @Value("${app.assessment.candidate-code.hmac-key:}") String hmacKey) {
        this.hmacKey = hmacKey == null ? "" : hmacKey;
    }

    public String generate(AssessmentCandidateCodeFormat format) {
        return generate(format, 6);
    }

    public String generate(AssessmentCandidateCodeFormat format, int length) {
        if (length < 6 || length > 12) {
            throw new IllegalArgumentException("Candidate access code length must be between 6 and 12.");
        }
        char[] alphabet = format == AssessmentCandidateCodeFormat.NUMERIC ? NUMERIC : ALPHANUMERIC;
        StringBuilder code = new StringBuilder(length);
        for (int index = 0; index < length; index++) {
            code.append(alphabet[RANDOM.nextInt(alphabet.length)]);
        }
        return code.toString();
    }

    public String normalize(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    public boolean hasValidFormat(String code, AssessmentCandidateCodeFormat format) {
        return hasValidFormat(code, format, 6);
    }

    public boolean hasValidFormat(String code, AssessmentCandidateCodeFormat format, int length) {
        if (code == null || code.length() != length || length < 6 || length > 12 || format == null) return false;
        char[] alphabet = format == AssessmentCandidateCodeFormat.NUMERIC ? NUMERIC : ALPHANUMERIC;
        for (int index = 0; index < code.length(); index++) {
            boolean accepted = false;
            for (char candidate : alphabet) {
                if (code.charAt(index) == candidate) {
                    accepted = true;
                    break;
                }
            }
            if (!accepted) return false;
        }
        return true;
    }

    public boolean isLegacyCode(String code) {
        return code != null && LEGACY_CODE.matcher(code).matches();
    }

    public String hash(String normalizedCode) {
        byte[] key = hmacKey.getBytes(StandardCharsets.UTF_8);
        if (key.length < 32) {
            throw new IllegalStateException(
                    "Candidate access code HMAC key must be configured with at least 32 bytes.");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(normalizedCode.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Candidate access code protection is unavailable.", exception);
        }
    }
}
