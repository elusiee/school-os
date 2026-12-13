package com.empuci.school_mgt_system.modules.admin.service.discovery;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Normalisation and keyed protection for identifiers used by discovery.
 *
 * <p>Normalisation is deliberately discovery-specific: trim + lowercase (ROOT
 * locale). Existing registration/account creation stores email verbatim and
 * login looks it up verbatim, so this class does NOT claim its normalisation is
 * equivalent to the registration contract. The school lookup consequently uses
 * {@code lower(u.email) = :normalizedEmail} so any stored casing is found while
 * existing login behaviour stays untouched. NFKC is intentionally not applied
 * because no existing account path applies it.</p>
 */
@Service
@Slf4j
public class SchoolDiscoveryHmacService {

    private static final String ALGORITHM = "HmacSHA256";
    private static final String DOMAIN_EMAIL = "school-discovery/email/v1:";
    private static final String DOMAIN_CODE = "school-discovery/code/v1:";
    private static final String DOMAIN_TOKEN = "school-discovery/token/v1:";
    private static final String DOMAIN_IP = "school-discovery/ip/v1:";
    private static final String DEV_HMAC_FALLBACK = "dev-only-discovery-hmac-key-not-for-production";
    private static final String DEV_TOKEN_FALLBACK = "dev-only-discovery-token-secret-not-for-production";

    private final SchoolDiscoveryProperties properties;
    private final Environment environment;
    private final Map<String, byte[]> keys = new LinkedHashMap<>();
    private byte[] tokenSecret;

    public SchoolDiscoveryHmacService(SchoolDiscoveryProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @PostConstruct
    void initialise() {
        String activeId = blankToDefault(properties.getHmacKeyId(), "v1");
        keys.put(activeId, decodeSecret(properties.getHmacKey(), DEV_HMAC_FALLBACK, 16, "school discovery HMAC key"));
        if (properties.getPreviousHmacKeyId() != null && !properties.getPreviousHmacKeyId().isBlank()
                && properties.getPreviousHmacKey() != null && !properties.getPreviousHmacKey().isBlank()) {
            keys.put(properties.getPreviousHmacKeyId().trim(),
                    decodeSecret(properties.getPreviousHmacKey(), null, 16, "previous school discovery HMAC key"));
        }
        tokenSecret = decodeSecret(properties.getTokenSecret(), DEV_TOKEN_FALLBACK, 32,
                "school discovery token secret");
        log.info("School discovery key ring initialised with {} HMAC key version(s)", keys.size());
    }

    private byte[] decodeSecret(String configured, String devFallback, int minimumBytes, String label) {
        if (configured == null || configured.isBlank()) {
            if (!environment.matchesProfiles("dev", "test", "migrate")) {
                throw new IllegalStateException(label + " must be configured outside dev/test/migrate profiles");
            }
            if (devFallback == null) return new byte[0];
            return devFallback.getBytes(StandardCharsets.UTF_8);
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(configured.trim());
        } catch (IllegalArgumentException ex) {
            decoded = configured.getBytes(StandardCharsets.UTF_8);
        }
        if (decoded.length < minimumBytes) {
            throw new IllegalStateException(label + " must be at least " + minimumBytes + " bytes");
        }
        return decoded;
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    /** Trim + lowercase(ROOT). No NFKC: no existing account path applies it. */
    public String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    public String activeKeyId() {
        return blankToDefault(properties.getHmacKeyId(), "v1");
    }

    /** All configured key versions, used to find rows written before a rotation. */
    public List<String> keyVersions() {
        return List.copyOf(keys.keySet());
    }

    public String emailHmac(String normalizedEmail) {
        return emailHmac(normalizedEmail, activeKeyId());
    }

    public String emailHmac(String normalizedEmail, String keyId) {
        byte[] key = keys.get(keyId);
        if (key == null) throw new IllegalArgumentException("Unknown discovery HMAC key version");
        return keyId + ":" + encode(hmac(key, DOMAIN_EMAIL + normalizedEmail));
    }

    /** Computes every keyed identifier for a normalized email (used for DB lookups). */
    public Map<String, String> allEmailHmacs(String normalizedEmail) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String version : keys.keySet()) result.put(version, emailHmac(normalizedEmail, version));
        return result;
    }

    public String codeHmac(String code, UUID challengeId, String keyId) {
        byte[] key = keys.get(keyId);
        if (key == null) throw new IllegalArgumentException("Unknown discovery HMAC key version");
        return encode(hmac(key, DOMAIN_CODE + challengeId + ":" + code));
    }

    /** Tries every configured key so old challenges remain verifiable during rotation. */
    public boolean codeMatches(String presentedCode, String storedHmac, UUID challengeId) {
        for (String version : keys.keySet()) {
            if (constantTimeEquals(codeHmac(presentedCode, challengeId, version), storedHmac)) return true;
        }
        return false;
    }

    public String tokenHash(String rawToken) {
        return encode(hmac(tokenSecret, DOMAIN_TOKEN + rawToken));
    }

    public String ipHash(String ip) {
        return encode(hmac(tokenSecret, DOMAIN_IP + (ip == null ? "unknown" : ip)));
    }

    public boolean constantTimeEquals(String left, String right) {
        if (left == null || right == null) return false;
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8),
                right.getBytes(StandardCharsets.UTF_8));
    }

    private static String encode(byte[] value) {
        return Base64.getEncoder().encodeToString(value);
    }

    private static byte[] hmac(byte[] key, String message) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(key, ALGORITHM));
            return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to compute discovery HMAC", ex);
        }
    }
}
