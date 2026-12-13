package com.empuci.school_mgt_system.modules.admin.service.discovery;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.UUID;

/**
 * Issues and validates discovery-only tokens. Uses a dedicated signing secret,
 * never {@code app.jwt.secret}, and strict purpose/audience/issuer claims, so a
 * discovery token can never authenticate a school or platform-admin request.
 */
@Service
public class SchoolDiscoveryTokenService {

    public static final String TYPE_DISCOVERY = "school-discovery";
    public static final String TYPE_SELECTION = "school-selection";
    private static final String AUDIENCE = "school-discovery";
    private static final String ISSUER = "school-os-discovery";

    public record DiscoveryClaims(UUID sessionId, String emailHmac) {}
    public record SelectionClaims(UUID sessionId, String emailHmac, UUID schoolId, String schoolSlug) {}

    private final SecretKey key;
    private final SchoolDiscoveryProperties properties;

    public SchoolDiscoveryTokenService(SchoolDiscoveryProperties properties,
                                       SchoolDiscoveryHmacService hmacService) {
        this.properties = properties;
        String secret = properties.getTokenSecret();
        // HMAC service validates the secret on start-up; fall back only for dev/test.
        if (secret == null || secret.isBlank()) {
            secret = "dev-only-discovery-token-secret-not-for-production";
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateDiscoveryToken(UUID sessionId, String emailHmac) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(ISSUER)
                .claim("aud", AUDIENCE)
                .claim("typ", TYPE_DISCOVERY)
                .subject(emailHmac)
                .id(sessionId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(properties.getCodeTtlSeconds())))
                .signWith(key)
                .compact();
    }

    public DiscoveryClaims parseDiscoveryToken(String token) {
        Claims claims = parseVerified(token, TYPE_DISCOVERY);
        return new DiscoveryClaims(UUID.fromString(claims.getId()), claims.getSubject());
    }

    public String generateSelectionToken(UUID sessionId, String emailHmac, UUID schoolId, String schoolSlug) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(ISSUER)
                .claim("aud", AUDIENCE)
                .claim("typ", TYPE_SELECTION)
                .subject(emailHmac)
                .id(sessionId.toString())
                .claim("school_id", schoolId.toString())
                .claim("school_slug", schoolSlug)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(properties.getSelectionTtlSeconds())))
                .signWith(key)
                .compact();
    }

    public SelectionClaims parseSelectionToken(String token) {
        Claims claims = parseVerified(token, TYPE_SELECTION);
        return new SelectionClaims(
                UUID.fromString(claims.getId()),
                claims.getSubject(),
                UUID.fromString(claims.get("school_id", String.class)),
                claims.get("school_slug", String.class));
    }

    private Claims parseVerified(String token, String expectedType) {
        if (token == null || token.isBlank()) throw new IllegalArgumentException("Missing discovery token");
        Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        if (!expectedType.equals(claims.get("typ", String.class))
                || !hasAudience(claims)
                || !ISSUER.equals(claims.getIssuer())) {
            throw new IllegalArgumentException("Invalid discovery token purpose");
        }
        return claims;
    }

    private static boolean hasAudience(Claims claims) {
        Object audience = claims.get("aud");
        if (audience instanceof Collection<?> values) return values.contains(AUDIENCE);
        return AUDIENCE.equals(String.valueOf(audience));
    }
}
