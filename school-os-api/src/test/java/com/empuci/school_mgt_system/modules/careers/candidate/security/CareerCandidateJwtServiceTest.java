package com.empuci.school_mgt_system.modules.careers.candidate.security;

import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CareerCandidateJwtServiceTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef";

    private CareerCandidateJwtService service() {
        return new CareerCandidateJwtService(SECRET, "ALONSOME", 30, 14);
    }

    private CareerCandidateAccount account() {
        return CareerCandidateAccount.builder()
                .id(UUID.randomUUID())
                .emailNormalized("candidate@example.com")
                .firstName("Jane")
                .lastName("Doe")
                .passwordHash("hash")
                .active(true)
                .build();
    }

    @Test
    void generatesAndParsesCandidateToken() {
        CareerCandidateJwtService svc = service();
        CareerCandidateAccount candidate = account();

        String token = svc.generateAccessToken(candidate);
        Claims claims = svc.parseAccessToken(token);

        assertEquals(candidate.getId().toString(), claims.getSubject());
        assertEquals("candidate@example.com", claims.get("email", String.class));
        assertEquals(CareerCandidateJwtService.TOKEN_TYPE, claims.get("typ", String.class));
        assertEquals("ALONSOME", claims.getIssuer());
        assertTrue(claims.getAudience().contains(CareerCandidateJwtService.AUDIENCE));
    }

    @Test
    void rejectsWrongTokenType() {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String wrongType = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer("ALONSOME")
                .audience().add(CareerCandidateJwtService.AUDIENCE).and()
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(5, ChronoUnit.MINUTES)))
                .claims(Map.of("typ", "school-discovery", "email", "x@example.com"))
                .signWith(key)
                .compact();

        assertThrows(IllegalArgumentException.class, () -> service().parseAccessToken(wrongType));
    }

    @Test
    void rejectsWrongAudience() {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String wrongAudience = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer("ALONSOME")
                .audience().add("school-os-web").and()
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(5, ChronoUnit.MINUTES)))
                .claims(Map.of("typ", CareerCandidateJwtService.TOKEN_TYPE, "email", "x@example.com"))
                .signWith(key)
                .compact();

        assertThrows(Exception.class, () -> service().parseAccessToken(wrongAudience));
    }

    @Test
    void rejectsExpiredToken() {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String expired = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer("ALONSOME")
                .audience().add(CareerCandidateJwtService.AUDIENCE).and()
                .issuedAt(Date.from(Instant.now().minus(2, ChronoUnit.HOURS)))
                .expiration(Date.from(Instant.now().minus(1, ChronoUnit.HOURS)))
                .claims(Map.of("typ", CareerCandidateJwtService.TOKEN_TYPE, "email", "x@example.com"))
                .signWith(key)
                .compact();

        assertThrows(Exception.class, () -> service().parseAccessToken(expired));
    }

    @Test
    void hashTokenIsDeterministic() {
        CareerCandidateJwtService svc = service();
        assertEquals(svc.hashToken("abc"), svc.hashToken("abc"));
        assertNotEquals(svc.hashToken("abc"), svc.hashToken("def"));
    }
}
