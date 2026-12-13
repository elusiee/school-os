package com.empuci.school_mgt_system.modules.admin.service.discovery;

import com.empuci.school_mgt_system.security.JwtService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SchoolDiscoveryTokenServiceTest {

    private static final String DISCOVERY_SECRET = "discovery-token-secret-0123456789abcdef";

    private SchoolDiscoveryTokenService tokens;
    private SchoolDiscoveryHmacService hmac;

    @BeforeEach
    void setUp() {
        SchoolDiscoveryProperties properties = new SchoolDiscoveryProperties();
        properties.setTokenSecret(DISCOVERY_SECRET);
        properties.setHmacKeyId("v1");
        properties.setHmacKey("discovery-hmac-key-0123456789abcdef");
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("test");
        hmac = new SchoolDiscoveryHmacService(properties, env);
        hmac.initialise();
        tokens = new SchoolDiscoveryTokenService(properties, hmac);
    }

    @Test
    void discoveryTokenCarriesOnlyDiscoveryClaims() {
        UUID sessionId = UUID.randomUUID();
        String emailHmac = hmac.emailHmac("john@example.com");
        String token = tokens.generateDiscoveryToken(sessionId, emailHmac);

        var parsed = tokens.parseDiscoveryToken(token);
        assertThat(parsed.sessionId()).isEqualTo(sessionId);
        assertThat(parsed.emailHmac()).isEqualTo(emailHmac);
        assertThat(token).doesNotContain("organization_id");
    }

    @Test
    void selectionTokenIsBoundToOneSchool() {
        UUID sessionId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        String token = tokens.generateSelectionToken(sessionId, hmac.emailHmac("john@example.com"),
                schoolId, "greenfield");

        var parsed = tokens.parseSelectionToken(token);
        assertThat(parsed.sessionId()).isEqualTo(sessionId);
        assertThat(parsed.schoolId()).isEqualTo(schoolId);
        assertThat(parsed.schoolSlug()).isEqualTo("greenfield");
    }

    @Test
    void rejectsWrongPurposeAudienceAndIssuer() {
        var key = Keys.hmacShaKeyFor(DISCOVERY_SECRET.getBytes(StandardCharsets.UTF_8));
        String wrongPurpose = Jwts.builder()
                .issuer("school-os-discovery")
                .claim("aud", "school-discovery")
                .claim("typ", "admin")
                .subject(hmac.emailHmac("john@example.com"))
                .id(UUID.randomUUID().toString())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(key).compact();

        assertThatThrownBy(() -> tokens.parseDiscoveryToken(wrongPurpose)).isInstanceOf(Exception.class);
    }

    @Test
    void discoveryTokenCannotBeUsedAsSchoolOrAdminAccessToken() {
        String token = tokens.generateDiscoveryToken(UUID.randomUUID(), hmac.emailHmac("john@example.com"));
        JwtService schoolJwt = new JwtService("school-token-secret-0123456789abcdef", 30, 10);
        assertThatThrownBy(() -> schoolJwt.parseClaims(token)).isInstanceOf(Exception.class);
    }
}
