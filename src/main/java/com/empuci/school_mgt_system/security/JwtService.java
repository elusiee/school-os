package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.modules.identity.dto.response.AuthorizationAssignment;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Component
public class JwtService {

    private final SecretKey secretKey;
    private final long expirationMinutes;
    private final long impersonationExpirationMinutes;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-minutes:30}") long expirationMinutes,
            @Value("${app.jwt.impersonation-expiration-minutes:10}") long impersonationExpirationMinutes
    ) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes());
        this.expirationMinutes = expirationMinutes;
        this.impersonationExpirationMinutes = impersonationExpirationMinutes;
    }

    /**
     * Generates a context-rich, multi-tenant Access Token.
     * Evaluates scope mapping dynamically from user role assignments to build out the permission claims.
     */
    public String generateToken(User user, Organization organization) {
        return generateToken(user, organization, null);
    }

    public String generateImpersonationToken(User user, Organization organization, UUID actingAdminId) {
        return generateToken(user, organization, actingAdminId);
    }

    private String generateToken(User user, Organization organization, UUID actingAdminId) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .subject(user.getId().toString())
                .claim("organization_id", organization.getId().toString())
                .claim("email", user.getEmail())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(
                        actingAdminId == null ? expirationMinutes : impersonationExpirationMinutes,
                        ChronoUnit.MINUTES)));
        if (actingAdminId != null) {
            builder.claim("type", "impersonation")
                    .claim("acting_admin_id", actingAdminId.toString())
                    .claim("target_organization_id", organization.getId().toString());
        }
        return builder.signWith(secretKey).compact();
    }

    public String generateRefreshToken(UUID userId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(userId.toString())
                .claim("type", "refresh")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(7, ChronoUnit.DAYS)))
                .signWith(secretKey)
                .compact();
    }

    public Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean isRefreshTokenValid(String token) {
        try {
            Claims claims = parseClaims(token);
            String type = claims.get("type", String.class);
            return "refresh".equals(type);
        } catch (Exception e) {
            return false;
        }
    }

    public UUID getUserIdFromToken(String token) {
        Claims claims = parseClaims(token);
        return UUID.fromString(claims.getSubject());
    }

    public Instant getExpirationFromToken(String token) {
        Claims claims = parseClaims(token);
        return claims.getExpiration().toInstant();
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
}
