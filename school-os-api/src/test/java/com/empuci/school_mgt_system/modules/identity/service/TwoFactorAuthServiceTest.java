package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.common.twofactor.RecoveryCodeService;
import com.empuci.school_mgt_system.common.twofactor.TotpService;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorAttemptGuard;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorProperties;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorSecretCipher;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorTokens;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorChallengeResponse;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorRecoveryCodesResponse;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorSetupResponse;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserTwoFactorAuth;
import com.empuci.school_mgt_system.modules.identity.entity.UserTwoFactorChallenge;
import com.empuci.school_mgt_system.modules.identity.entity.UserTwoFactorRecoveryCode;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserTwoFactorAuthRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserTwoFactorChallengeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserTwoFactorRecoveryCodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TwoFactorAuthServiceTest {

    private final UserTwoFactorAuthRepository authRepository =
            mock(UserTwoFactorAuthRepository.class);
    private final UserTwoFactorRecoveryCodeRepository recoveryCodeRepository =
            mock(UserTwoFactorRecoveryCodeRepository.class);
    private final UserTwoFactorChallengeRepository challengeRepository =
            mock(UserTwoFactorChallengeRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private final TwoFactorProperties properties = properties();
    private final TwoFactorSecretCipher cipher = new TwoFactorSecretCipher(properties);
    private final TotpService totp = new TotpService(properties);
    private final RecoveryCodeService recoveryCodes = new RecoveryCodeService();
    private final TwoFactorAttemptGuard attempts = new TwoFactorAttemptGuard(properties);

    private final TwoFactorAuthService service = new TwoFactorAuthService(
            authRepository,
            recoveryCodeRepository,
            challengeRepository,
            userRepository,
            cipher,
            totp,
            recoveryCodes,
            attempts,
            properties,
            passwordEncoder);

    private final UUID userId = UUID.randomUUID();
    private final UUID organizationId = UUID.randomUUID();

    private static TwoFactorProperties properties() {
        TwoFactorProperties properties = new TwoFactorProperties();
        properties.setEnabled(true);
        properties.setIssuer("School OS");
        properties.setDigits(6);
        properties.setPeriodSeconds(30);
        properties.setWindow(1);
        properties.setChallengeTtlSeconds(300);
        properties.setEnrollmentTtlSeconds(600);
        properties.setRecoveryCodeCount(10);
        properties.setMaxAttempts(5);
        properties.setAttemptWindowSeconds(900);
        properties.setEncryptionKey(Base64.getEncoder().encodeToString(
                "school-os-test-two-factor-key-32".getBytes(StandardCharsets.US_ASCII)));
        return properties;
    }

    @BeforeEach
    void resetAttemptGuard() {
        attempts.clear("2fa-login-account:" + userId + ":unknown");
        attempts.clear("2fa-login:" + userId + ":1.2.3.4");
    }

    @Test
    void setupReturnsProvisioningUriAndStoresOnlyCiphertext() {
        when(authRepository.findForUpdate(userId, organizationId)).thenReturn(Optional.empty());

        TwoFactorSetupResponse response = service.setup(userId, organizationId, "teacher@school.test");

        assertThat(response.secret()).matches("[A-Z2-7]+");
        assertThat(response.otpauthUri()).startsWith("otpauth://totp/");
        assertThat(response.otpauthUri()).contains("secret=" + response.secret());
        assertThat(response.expiresIn()).isEqualTo(600);

        verify(authRepository).save(any(UserTwoFactorAuth.class));
    }

    @Test
    void confirmEnrollmentActivatesAccountAndIssuesRecoveryCodes() {
        String secret = totp.generateSecret();
        UserTwoFactorAuth config = UserTwoFactorAuth.builder()
                .userId(userId)
                .organizationId(organizationId)
                .enabled(false)
                .pendingSecretCiphertext(cipher.encrypt(secret, "school-user:" + userId))
                .pendingExpiresAt(Instant.now().plusSeconds(300))
                .build();
        when(authRepository.findForUpdate(userId, organizationId)).thenReturn(Optional.of(config));

        String code = totp.codeForStep(secret, totp.currentStep());
        TwoFactorRecoveryCodesResponse response =
                service.confirmEnrollment(userId, organizationId, code, "1.2.3.4");

        assertThat(response.recoveryCodes()).hasSize(10);
        assertThat(config.isEnabled()).isTrue();
        assertThat(config.getSecretCiphertext()).isNotNull();
        assertThat(config.getPendingSecretCiphertext()).isNull();
        assertThat(config.getLastAcceptedTimeStep()).isNotNull();
        verify(recoveryCodeRepository).deleteAllForUser(userId);
        verify(recoveryCodeRepository).saveAll(any());
    }

    @Test
    void confirmEnrollmentRejectsExpiredPendingSecret() {
        UserTwoFactorAuth config = UserTwoFactorAuth.builder()
                .userId(userId)
                .organizationId(organizationId)
                .enabled(false)
                .pendingSecretCiphertext(cipher.encrypt("SECRET", "school-user:" + userId))
                .pendingExpiresAt(Instant.now().minusSeconds(30))
                .build();
        when(authRepository.findForUpdate(userId, organizationId)).thenReturn(Optional.of(config));

        assertThatThrownBy(() -> service.confirmEnrollment(userId, organizationId, "123456", null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(400);
        assertThat(config.isEnabled()).isFalse();
    }

    @Test
    void loginChallengeIsBoundToTheRequestingTenant() {
        String rawToken = TwoFactorTokens.newChallengeToken();
        UserTwoFactorChallenge challenge = challenge(rawToken, organizationId, Instant.now().plusSeconds(300));
        when(challengeRepository.findForUpdate(TwoFactorTokens.hash(rawToken), "SCHOOL"))
                .thenReturn(Optional.of(challenge));

        assertThatThrownBy(() -> service.verifyLoginChallenge(
                rawToken, "123456", UUID.randomUUID(), "1.2.3.4"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(401);
        assertThat(challenge.getConsumedAt()).isNull();
    }

    @Test
    void loginChallengeIsSingleUse() {
        String secret = totp.generateSecret();
        UserTwoFactorAuth config = enabledConfig(secret, null);
        String rawToken = TwoFactorTokens.newChallengeToken();
        UserTwoFactorChallenge challenge = challenge(rawToken, organizationId, Instant.now().plusSeconds(300));

        when(challengeRepository.findForUpdate(TwoFactorTokens.hash(rawToken), "SCHOOL"))
                .thenReturn(Optional.of(challenge));
        when(authRepository.findForUpdate(userId, organizationId)).thenReturn(Optional.of(config));

        UUID verified = service.verifyLoginChallenge(
                rawToken, totp.codeForStep(secret, totp.currentStep()), organizationId, "1.2.3.4");

        assertThat(verified).isEqualTo(userId);
        assertThat(challenge.getConsumedAt()).isNotNull();

        assertThatThrownBy(() -> service.verifyLoginChallenge(
                rawToken, totp.codeForStep(secret, totp.currentStep()), organizationId, "1.2.3.4"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void expiredChallengeIsRejected() {
        String rawToken = TwoFactorTokens.newChallengeToken();
        UserTwoFactorChallenge challenge = challenge(rawToken, organizationId, Instant.now().minusSeconds(1));
        when(challengeRepository.findForUpdate(TwoFactorTokens.hash(rawToken), "SCHOOL"))
                .thenReturn(Optional.of(challenge));

        assertThatThrownBy(() -> service.verifyLoginChallenge(
                rawToken, "123456", organizationId, "1.2.3.4"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(401);
        assertThat(challenge.getConsumedAt()).isNull();
    }

    @Test
    void recoveryCodeCompletesLoginOnlyOnce() {
        String secret = totp.generateSecret();
        UserTwoFactorAuth config = enabledConfig(secret, null);
        String recoveryCode = recoveryCodes.generate(1).get(0);
        String salt = recoveryCodes.newSalt();
        UserTwoFactorRecoveryCode row = UserTwoFactorRecoveryCode.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .salt(salt)
                .codeHash(recoveryCodes.hash(recoveryCode, salt))
                .build();

        String firstToken = TwoFactorTokens.newChallengeToken();
        UserTwoFactorChallenge firstChallenge =
                challenge(firstToken, organizationId, Instant.now().plusSeconds(300));
        when(challengeRepository.findForUpdate(TwoFactorTokens.hash(firstToken), "SCHOOL"))
                .thenReturn(Optional.of(firstChallenge));
        when(authRepository.findForUpdate(userId, organizationId)).thenReturn(Optional.of(config));
        when(recoveryCodeRepository.findByUserIdAndConsumedAtIsNull(userId))
                .thenReturn(List.of(row));
        when(recoveryCodeRepository.consume(eq(row.getId()), any(Instant.class))).thenReturn(1);

        assertThat(service.verifyLoginChallenge(
                firstToken, recoveryCode, organizationId, "1.2.3.4")).isEqualTo(userId);
        assertThat(firstChallenge.getConsumedAt()).isNotNull();

        String secondToken = TwoFactorTokens.newChallengeToken();
        UserTwoFactorChallenge secondChallenge =
                challenge(secondToken, organizationId, Instant.now().plusSeconds(300));
        when(challengeRepository.findForUpdate(TwoFactorTokens.hash(secondToken), "SCHOOL"))
                .thenReturn(Optional.of(secondChallenge));
        when(recoveryCodeRepository.consume(eq(row.getId()), any(Instant.class))).thenReturn(0);

        assertThatThrownBy(() -> service.verifyLoginChallenge(
                secondToken, recoveryCode, organizationId, "1.2.3.4"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(401);
    }

    @Test
    void regeneratingRecoveryCodesDeletesThePreviousSet() {
        String secret = totp.generateSecret();
        UserTwoFactorAuth config = enabledConfig(secret, null);
        when(authRepository.findForUpdate(userId, organizationId)).thenReturn(Optional.of(config));

        TwoFactorRecoveryCodesResponse response = service.regenerateRecoveryCodes(
                userId, organizationId,
                totp.codeForStep(secret, totp.currentStep()), "1.2.3.4");

        assertThat(response.recoveryCodes()).hasSize(10);
        verify(recoveryCodeRepository).deleteAllForUser(userId);
        verify(recoveryCodeRepository).saveAll(any());
    }

    @Test
    void replayedTotpStepIsRejectedOnAFreshChallenge() {        String secret = totp.generateSecret();
        long step = totp.currentStep();
        UserTwoFactorAuth config = enabledConfig(secret, step);
        String rawToken = TwoFactorTokens.newChallengeToken();
        UserTwoFactorChallenge challenge = challenge(rawToken, organizationId, Instant.now().plusSeconds(300));

        when(challengeRepository.findForUpdate(TwoFactorTokens.hash(rawToken), "SCHOOL"))
                .thenReturn(Optional.of(challenge));
        when(authRepository.findForUpdate(userId, organizationId)).thenReturn(Optional.of(config));

        assertThatThrownBy(() -> service.verifyLoginChallenge(
                rawToken, totp.codeForStep(secret, step), organizationId, "1.2.3.4"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(401);
        assertThat(challenge.getConsumedAt()).isNull();
    }

    @Test
    void disableRequiresTheCurrentPassword() {
        String secret = totp.generateSecret();
        UserTwoFactorAuth config = enabledConfig(secret, null);
        User user = User.builder()
                .id(userId)
                .email("teacher@school.test")
                .passwordHash(passwordEncoder.encode("correct-password"))
                .build();

        when(authRepository.findForUpdate(userId, organizationId)).thenReturn(Optional.of(config));
        when(userRepository.findByOrganizationIdAndId(organizationId, userId))
                .thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.disable(
                userId, organizationId, "wrong-password", "123456", "1.2.3.4"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(401);
        verify(authRepository, never()).delete(any());
    }

    @Test
    void disableRemovesConfigRecoveryCodesAndChallenges() {
        String secret = totp.generateSecret();
        UserTwoFactorAuth config = enabledConfig(secret, null);
        User user = User.builder()
                .id(userId)
                .email("teacher@school.test")
                .passwordHash(passwordEncoder.encode("correct-password"))
                .build();

        when(authRepository.findForUpdate(userId, organizationId)).thenReturn(Optional.of(config));
        when(userRepository.findByOrganizationIdAndId(organizationId, userId))
                .thenReturn(Optional.of(user));

        service.disable(userId, organizationId, "correct-password",
                totp.codeForStep(secret, totp.currentStep()), "1.2.3.4");

        verify(challengeRepository).invalidateActive(eq(userId), eq("LOGIN"), any(Instant.class));
        verify(recoveryCodeRepository).deleteAllForUser(userId);
        verify(authRepository).delete(config);
    }

    @Test
    void disabledFeatureRefusesSetup() {
        properties.setEnabled(false);

        assertThatThrownBy(() -> service.setup(userId, organizationId, "teacher@school.test"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(503);
    }

    @Test
    void createLoginChallengeStoresHashedTokenOnly() {
        String secret = totp.generateSecret();
        when(authRepository.findByUserIdAndOrganizationId(userId, organizationId))
                .thenReturn(Optional.of(enabledConfig(secret, null)));

        TwoFactorChallengeResponse response = service.createLoginChallenge(userId, organizationId);

        assertThat(response.requiresTwoFactor()).isTrue();
        assertThat(response.expiresIn()).isEqualTo(300);
        assertThat(response.challengeToken()).isNotBlank();
        verify(challengeRepository).invalidateActive(eq(userId), eq("LOGIN"), any(Instant.class));
        verify(challengeRepository).save(any(UserTwoFactorChallenge.class));
    }

    private UserTwoFactorAuth enabledConfig(String secret, Long lastAcceptedStep) {
        return UserTwoFactorAuth.builder()
                .userId(userId)
                .organizationId(organizationId)
                .enabled(true)
                .secretCiphertext(cipher.encrypt(secret, "school-user:" + userId))
                .lastAcceptedTimeStep(lastAcceptedStep)
                .enabledAt(Instant.now())
                .build();
    }

    private UserTwoFactorChallenge challenge(String rawToken, UUID organization,
                                             Instant expiresAt) {
        return UserTwoFactorChallenge.builder()
                .userId(userId)
                .organizationId(organization)
                .tokenHash(TwoFactorTokens.hash(rawToken))
                .purpose("LOGIN")
                .domain("SCHOOL")
                .expiresAt(expiresAt)
                .attempts(0)
                .build();
    }
}
