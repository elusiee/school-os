package com.empuci.school_mgt_system.modules.admin.service.discovery;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SchoolDiscoveryHmacServiceTest {

    private SchoolDiscoveryProperties properties;
    private SchoolDiscoveryHmacService service;

    @BeforeEach
    void setUp() {
        properties = new SchoolDiscoveryProperties();
        properties.setHmacKeyId("v1");
        properties.setHmacKey(Base64.getEncoder().encodeToString(
                "test-discovery-hmac-key-0123456789abcdef".getBytes(StandardCharsets.UTF_8)));
        properties.setTokenSecret("test-discovery-token-secret-0123456789abcdef");
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("test");
        service = new SchoolDiscoveryHmacService(properties, env);
        service.initialise();
    }

    @Test
    void normalizesOnlyTrimAndLowercaseWithoutNfkc() {
        assertThat(service.normalizeEmail("  John@Example.COM  ")).isEqualTo("john@example.com");
        // NFKC would change this; discovery deliberately does not apply it.
        String compatibility = "\uFF21BC@example.com";
        assertThat(service.normalizeEmail(compatibility)).isNotEqualTo("abc@example.com");
    }

    @Test
    void emailHmacIsKeyedVersionedAndDeterministic() {
        String first = service.emailHmac("john@example.com");
        assertThat(first).startsWith("v1:");
        assertThat(first).isEqualTo(service.emailHmac("john@example.com"));
        assertThat(first).isNotEqualTo(service.emailHmac("jane@example.com"));
        assertThat(first).doesNotContain("john@example.com");
    }

    @Test
    void previousKeyVersionStillVerifiesCodesAfterRotation() {
        UUID challengeId = UUID.randomUUID();
        String stored = service.codeHmac("123456", challengeId, "v1");
        properties.setPreviousHmacKey(Base64.getEncoder().encodeToString(
                "old-discovery-hmac-key-0123456789abcdef".getBytes(StandardCharsets.UTF_8)));
        properties.setPreviousHmacKeyId("v0");
        service.initialise();
        assertThat(service.codeMatches("123456", stored, challengeId)).isTrue();
        assertThat(service.codeMatches("654321", stored, challengeId)).isFalse();
    }

    @Test
    void tokenHashIsKeyedAndStable() {
        assertThat(service.tokenHash("raw-token"))
                .isEqualTo(service.tokenHash("raw-token"))
                .isNotEqualTo(service.tokenHash("other-token"));
    }

    @Test
    void secretsAreRequiredOutsideDevTestAndMigrate() {
        SchoolDiscoveryProperties blank = new SchoolDiscoveryProperties();
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");
        SchoolDiscoveryHmacService failing = new SchoolDiscoveryHmacService(blank, prod);
        assertThatThrownBy(failing::initialise)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be configured");
    }
}
