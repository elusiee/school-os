package com.empuci.school_mgt_system.modules.admin.service.discovery;

import com.empuci.school_mgt_system.modules.admin.entity.discovery.SchoolDiscoveryChallenge;
import com.empuci.school_mgt_system.modules.admin.entity.discovery.SchoolDiscoverySession;
import com.empuci.school_mgt_system.modules.admin.repository.discovery.SchoolDiscoveryChallengeRepository;
import com.empuci.school_mgt_system.modules.admin.repository.discovery.SchoolDiscoverySessionRepository;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.modules.identity.dto.discovery.DiscoveryDtos.*;
import com.empuci.school_mgt_system.security.ratelimit.RateLimitBucketStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SchoolDiscoveryServiceTest {

    private final SchoolDiscoveryChallengeRepository challenges = mock(SchoolDiscoveryChallengeRepository.class);
    private final SchoolDiscoverySessionRepository sessions = mock(SchoolDiscoverySessionRepository.class);
    private final SchoolDiscoveryMailService mail = mock(SchoolDiscoveryMailService.class);
    private final SchoolDiscoveryEligibilityService eligibility = mock(SchoolDiscoveryEligibilityService.class);
    private final RateLimitBucketStore rateLimits = mock(RateLimitBucketStore.class);
    private final PlatformAuditLogService audit = mock(PlatformAuditLogService.class);

    private SchoolDiscoveryProperties properties;
    private SchoolDiscoveryHmacService hmac;
    private SchoolDiscoveryTokenService tokens;
    private SchoolDiscoveryService service;

    @BeforeEach
    void setUp() {
        properties = new SchoolDiscoveryProperties();
        properties.setHmacKeyId("v1");
        properties.setHmacKey("discovery-hmac-key-0123456789abcdef");
        properties.setTokenSecret("discovery-token-secret-0123456789abcdef");
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("test");
        hmac = new SchoolDiscoveryHmacService(properties, env);
        hmac.initialise();
        tokens = new SchoolDiscoveryTokenService(properties, hmac);
        when(rateLimits.consume(anyList())).thenReturn(new RateLimitBucketStore.Decision(true, 0));
        when(challenges.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service = new SchoolDiscoveryService(challenges, sessions, hmac, tokens, mail, eligibility,
                properties, rateLimits, audit, mock(PlatformTransactionManager.class));
    }

    private SchoolDiscoveryChallenge stubChallenge() {
        SchoolDiscoveryChallenge challenge = SchoolDiscoveryChallenge.builder()
                .id(UUID.randomUUID())
                .emailHmac(hmac.emailHmac("john@example.com"))
                .keyVersion("v1")
                .codeHmac(hmac.codeHmac("123456", UUID.randomUUID(), "v1"))
                .attempts(0)
                .expiresAt(Instant.now().plusSeconds(600))
                .lastSentAt(Instant.now().minusSeconds(120))
                .sendsDay(LocalDate.now(ZoneOffset.UTC))
                .sendsToday(1)
                .createdAt(Instant.now())
                .build();
        when(challenges.findByEmailHmacForUpdate(anyString())).thenReturn(Optional.of(challenge));
        return challenge;
    }

    private String startAndCaptureCode() {
        service.start("  John@Example.com ", "203.0.113.10");
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(mail, atLeastOnce()).sendCode(eq("  John@Example.com "), code.capture(), anyInt());
        return code.getValue();
    }

    @Test
    void startReturnsGenericResponseAndDispatchesCode() {
        StartResponse response = service.start("john@example.com", "203.0.113.10");
        assertThat(response.message()).contains("If this email address has a School OS account");
        assertThat(response.expiresIn()).isEqualTo(600);
        verify(mail).sendCode(eq("john@example.com"), matches("\\d{6}"), eq(10));
    }

    @Test
    void resendWithinCooldownIsRejected() {
        SchoolDiscoveryChallenge challenge = stubChallenge();
        challenge.setLastSentAt(Instant.now());
        assertThatThrownBy(() -> service.start("john@example.com", "203.0.113.10"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Please wait");
    }

    @Test
    void fiveFailedAttemptsRevokeChallenge() {
        SchoolDiscoveryChallenge challenge = stubChallenge();
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> service.verify("john@example.com", "000000", "203.0.113.10"))
                    .isInstanceOf(ResponseStatusException.class);
        }
        assertThat(challenge.getAttempts()).isEqualTo(5);
        assertThat(challenge.getRevokedAt()).isNotNull();
        verify(audit, times(5)).record(any(), any(), any(), eq("CODE_FAILED"), any(), any(),
                any(), any(), any(), any(), eq(false));
    }

    @Test
    void codeIsSingleUse() {
        stubChallenge();
        String code = startAndCaptureCode();
        // start() created its own challenge; make verify use that same row.
        ArgumentCaptor<SchoolDiscoveryChallenge> saved = ArgumentCaptor.forClass(SchoolDiscoveryChallenge.class);
        verify(challenges).save(saved.capture());
        SchoolDiscoveryChallenge challenge = saved.getValue();
        when(challenges.findByEmailHmacForUpdate(anyString())).thenReturn(Optional.of(challenge));
        challenge.setCodeHmac(hmac.codeHmac(code, challenge.getId(), "v1"));

        service.verify("john@example.com", code, "203.0.113.10");
        assertThat(challenge.getCodeConsumedAt()).isNotNull();
        assertThatThrownBy(() -> service.verify("john@example.com", code, "203.0.113.10"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void unknownEmailAndWrongCodeShareOneGenericError() {
        when(challenges.findByEmailHmacForUpdate(anyString())).thenReturn(Optional.empty());
        ResponseStatusException unknown = catchThrowableOfType(
                () -> service.verify("john@example.com", "000000", "203.0.113.10"),
                ResponseStatusException.class);
        SchoolDiscoveryChallenge challenge = stubChallenge();
        ResponseStatusException wrong = catchThrowableOfType(
                () -> service.verify("john@example.com", "999999", "203.0.113.10"),
                ResponseStatusException.class);
        assertThat(unknown.getReason()).isEqualTo(wrong.getReason());
        assertThat(challenge.getAttempts()).isEqualTo(1);
    }

    @Test
    void tokenConsumptionIsAtomicAndBoundBeforeSchoolLookup() {
        stubChallenge();
        String code = startAndCaptureCode();
        ArgumentCaptor<SchoolDiscoveryChallenge> saved = ArgumentCaptor.forClass(SchoolDiscoveryChallenge.class);
        verify(challenges).save(saved.capture());
        SchoolDiscoveryChallenge challenge = saved.getValue();
        when(challenges.findByEmailHmacForUpdate(anyString())).thenReturn(Optional.of(challenge));
        challenge.setCodeHmac(hmac.codeHmac(code, challenge.getId(), "v1"));

        VerifyResponse issued = service.verify("john@example.com", code, "203.0.113.10");
        when(sessions.consumeAtomically(any(), any(), any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.schools(issued.discoveryToken(), "john@example.com", "203.0.113.10"))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(eligibility);

        ArgumentCaptor<UUID> id = ArgumentCaptor.forClass(UUID.class);
        ArgumentCaptor<String> emailHmac = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> tokenHash = ArgumentCaptor.forClass(String.class);
        verify(sessions).consumeAtomically(id.capture(), emailHmac.capture(), tokenHash.capture(), any());
        assertThat(id.getValue()).isEqualTo(tokens.parseDiscoveryToken(issued.discoveryToken()).sessionId());
        assertThat(emailHmac.getValue()).isEqualTo(challenge.getEmailHmac());
        assertThat(tokenHash.getValue()).isEqualTo(hmac.tokenHash(issued.discoveryToken()));
    }

    @Test
    void schoolsAreReturnedOnlyAfterSuccessfulConsumption() {
        stubChallenge();
        String code = startAndCaptureCode();
        ArgumentCaptor<SchoolDiscoveryChallenge> saved = ArgumentCaptor.forClass(SchoolDiscoveryChallenge.class);
        verify(challenges).save(saved.capture());
        SchoolDiscoveryChallenge challenge = saved.getValue();
        when(challenges.findByEmailHmacForUpdate(anyString())).thenReturn(Optional.of(challenge));
        challenge.setCodeHmac(hmac.codeHmac(code, challenge.getId(), "v1"));

        VerifyResponse issued = service.verify("john@example.com", code, "203.0.113.10");
        UUID schoolId = UUID.randomUUID();
        when(sessions.consumeAtomically(any(), any(), any(), any())).thenReturn(1);
        when(eligibility.findEligible("john@example.com")).thenReturn(List.of(
                new SchoolDiscoveryEligibilityService.EligibleSchool(schoolId, "Greenfield", "greenfield", "/logo")));

        SchoolsResponse response = service.schools(issued.discoveryToken(), "john@example.com", "203.0.113.10");
        assertThat(response.schools()).hasSize(1);
        assertThat(tokens.parseSelectionToken(response.schools().get(0).selectionToken()).schoolId())
                .isEqualTo(schoolId);
    }

    @Test
    void selectionRejectsDifferentSchool() {
        UUID sessionId = UUID.randomUUID();
        UUID schoolId = UUID.randomUUID();
        String emailHmac = hmac.emailHmac("john@example.com");
        String selection = tokens.generateSelectionToken(sessionId, emailHmac, schoolId, "greenfield");
        SchoolDiscoverySession session = SchoolDiscoverySession.builder()
                .id(sessionId).emailHmac(emailHmac).tokenHash("hash")
                .expiresAt(Instant.now().plusSeconds(300)).consumedAt(Instant.now()).build();
        when(sessions.findById(sessionId)).thenReturn(Optional.of(session));

        assertThatThrownBy(() -> service.select(selection, "john@example.com", UUID.randomUUID(), "203.0.113.10"))
                .isInstanceOf(ResponseStatusException.class);
    }

    private static <T extends Throwable> T catchThrowableOfType(Runnable action, Class<T> type) {
        try {
            action.run();
        } catch (Throwable thrown) {
            if (type.isInstance(thrown)) return type.cast(thrown);
            throw new AssertionError("Unexpected exception", thrown);
        }
        throw new AssertionError("Expected " + type.getSimpleName());
    }
}
