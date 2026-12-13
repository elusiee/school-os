package com.empuci.school_mgt_system.modules.careers.candidate.security;

import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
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
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

@Component
public class CareerCandidateJwtService {

    public static final String TOKEN_TYPE = "career-candidate";
    public static final String AUDIENCE = "school-os-careers";

    private final SecretKey secretKey;
    private final String issuer;
    private final long accessExpirationMinutes;
    private final long refreshExpirationDays;

    public CareerCandidateJwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.issuer:ALONSOME}") String issuer,
            @Value("${app.careers.jwt.access-expiration-minutes:30}") long accessExpirationMinutes,
            @Value("${app.careers.jwt.refresh-expiration-days:14}") long refreshExpirationDays
    ) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.issuer = issuer;
        this.accessExpirationMinutes = accessExpirationMinutes;
        this.refreshExpirationDays = refreshExpirationDays;
    }

    public String generateAccessToken(CareerCandidateAccount candidate) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(candidate.getId().toString())
                .issuer(issuer)
                .audience().add(AUDIENCE).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessExpirationMinutes, ChronoUnit.MINUTES)))
                .claims(Map.of(
                        "typ", TOKEN_TYPE,
                        "email", candidate.getEmailNormalized()
                ))
                .signWith(secretKey)
                .compact();
    }

    public String generateRefreshTokenValue() {
        return UUID.randomUUID() + "-" + UUID.randomUUID() + "-" + UUID.randomUUID();
    }

    public Instant accessTokenExpiry() {
        return Instant.now().plus(accessExpirationMinutes, ChronoUnit.MINUTES);
    }

    public Instant refreshTokenExpiry() {
        return Instant.now().plus(refreshExpirationDays, ChronoUnit.DAYS);
    }

    public long accessExpirationSeconds() {
        return accessExpirationMinutes * 60;
    }

    public Claims parseAccessToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(issuer)
                .requireAudience(AUDIENCE)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        String typ = claims.get("typ", String.class);
        if (!TOKEN_TYPE.equals(typ)) {
            throw new IllegalArgumentException("Not a career candidate token");
        }
        return claims;
    }

    public String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
