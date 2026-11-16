package com.empuci.school_mgt_system.modules.admin.security;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Component
public class AdminJwtService {

    private final SecretKey secretKey;
    private final long expirationMinutes;

    @Value("${app.jwt.issuer:ALONSOME}")
    private String issuer;

    public AdminJwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-minutes:30}") long expirationMinutes
    ) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMinutes = expirationMinutes;
    }

    /**
     * Generates a context-rich, multi-tenant Access Token.
     * Evaluates scope mapping dynamically from user role assignments to build out the permission claims.
     */
    public String generateToken(PlatformAdmin admin) {
        Instant now = Instant.now();

        return Jwts.builder()
                .subject(admin.getId().toString())
                .claims(Map.of("email", admin.getEmail(), "type", "admin"))
                .issuer(issuer)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expirationMinutes, ChronoUnit.MINUTES)))
                .signWith(secretKey)
                .compact();
    }

    public String generateRefreshToken(UUID adminId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(adminId.toString())
                .claim("type", "refresh")
                .issuer(issuer)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(7, ChronoUnit.DAYS)))
                .signWith(secretKey)
                .compact();
    }

    public Claims parseClaims(String token) {

        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        // Extra guard: refuse user-typed tokens that somehow share the secret
        if (!"admin".equals(claims.get("type"))) {
            throw new IllegalArgumentException("Not an admin token");
        }
        return claims;

    }

    public String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes());
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("Error executing token hashing protocol", e);
        }
    }

    public Instant getExpirationFromToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        return claims.getExpiration().toInstant();
    }
}
