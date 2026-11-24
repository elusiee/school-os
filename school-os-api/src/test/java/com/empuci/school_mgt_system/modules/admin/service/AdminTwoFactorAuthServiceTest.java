package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.common.twofactor.RecoveryCodeService;
import com.empuci.school_mgt_system.common.twofactor.TotpService;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorAttemptGuard;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorProperties;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorSecretCipher;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorTokens;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorStatusResponse;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdminChallenge;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdminRecoveryCode;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdminTwoFactorAuth;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminChallengeRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminRecoveryCodeRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminTwoFactorAuthRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminTwoFactorAuthServiceTest {

    private final PlatformAdminTwoFactorAuthRepository authRepository =
            mock(PlatformAdminTwoFactorAuthRepository.class);
    private final PlatformAdminRecoveryCodeRepository recoveryCodeRepository =
            mock(PlatformAdminRecoveryCodeRepository.class);
    private final PlatformAdminChallengeRepository challengeRepository =
            mock(PlatformAdminChallengeRepository.class);
    private final PlatformAdminRepository adminRepository = mock(PlatformAdminRepository.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private final TwoFactorProperties properties = properties();
    private final TwoFactorSecretCipher cipher = new TwoFactorSecretCipher(properties);
    private final TotpService totp = new TotpService(properties);
    private final RecoveryCodeService recoveryCodes = new RecoveryCodeService();
    private final TwoFactorAttemptGuard attempts = new TwoFactorAttemptGuard(properties);

    private final AdminTwoFactorAuthService service = new AdminTwoFactorAuthService(
            authRepository,
            recoveryCodeRepository,
            challengeRepository,
            adminRepository,
            cipher,
            totp,
            recoveryCodes,
            attempts,
            properties,
            passwordEncoder);

    private final UUID adminId = UUID.randomUUID();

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
                "admin-os-test-two-factor-key-32!".getBytes(StandardCharsets.US_ASCII)));
        return properties;
    }

    @Test
    void statusFlagsEnrollmentWhenAdminRolloutIsRequired() {
        properties.setAdminRequired(true);
        when(authRepository.findByAdminId(adminId)).thenReturn(Optional.empty());

        TwoFactorStatusResponse status = service.status(adminId);

        assertThat(status.enabled()).isFalse();
        assertThat(status.enrollmentRequired()).isTrue();
    }

    @Test
    void statusDoesNotRequireEnrollmentByDefault() {
        when(authRepository.findByAdminId(adminId)).thenReturn(Optional.empty());

        TwoFactorStatusResponse status = service.status(adminId);

        assertThat(status.enrollmentRequired()).isFalse();
    }

    @Test
    void adminChallengeUsesTheAdminDomainAndIsConsumedOnce() {
        String secret = totp.generateSecret();
        long step = totp.currentStep();
        PlatformAdminTwoFactorAuth config = PlatformAdminTwoFactorAuth.builder()
                .adminId(adminId)
                .enabled(true)
                .secretCiphertext(cipher.encrypt(secret, "platform-admin:" + adminId))
                .enabledAt(Instant.now())
                .build();

        String rawToken = TwoFactorTokens.newChallengeToken();
        PlatformAdminChallenge challenge = PlatformAdminChallenge.builder()
                .adminId(adminId)
                .tokenHash(TwoFactorTokens.hash(rawToken))
                .purpose("LOGIN")
                .domain("ADMIN")
                .expiresAt(Instant.now().plusSeconds(300))
                .attempts(0)
                .build();

        when(challengeRepository.findForUpdate(TwoFactorTokens.hash(rawToken), "ADMIN"))
                .thenReturn(Optional.of(challenge));
        when(authRepository.findForUpdate(adminId)).thenReturn(Optional.of(config));

        UUID verified = service.verifyLoginChallenge(
                rawToken, totp.codeForStep(secret, step), "10.0.0.1");

        assertThat(verified).isEqualTo(adminId);
        assertThat(challenge.getConsumedAt()).isNotNull();
        assertThat(config.getLastAcceptedTimeStep()).isEqualTo(step);

        assertThatThrownBy(() -> service.verifyLoginChallenge(
                rawToken, totp.codeForStep(secret, step), "10.0.0.1"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void adminChallengeCannotBeVerifiedAgainstAnUnknownToken() {
        assertThatThrownBy(() -> service.verifyLoginChallenge("raw", "123456", null))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(401);
    }

    @Test
    void adminRecoveryCodeCompletesLogin() {
        String recoveryCode = recoveryCodes.generate(1).get(0);
        String salt = recoveryCodes.newSalt();
        PlatformAdminRecoveryCode row = PlatformAdminRecoveryCode.builder()
                .id(UUID.randomUUID())
                .adminId(adminId)
                .salt(salt)
                .codeHash(recoveryCodes.hash(recoveryCode, salt))
                .build();
        PlatformAdminTwoFactorAuth config = PlatformAdminTwoFactorAuth.builder()
                .adminId(adminId)
                .enabled(true)
                .secretCiphertext(cipher.encrypt(
                        totp.generateSecret(), "platform-admin:" + adminId))
                .build();

        String rawToken = TwoFactorTokens.newChallengeToken();
        PlatformAdminChallenge challenge = PlatformAdminChallenge.builder()
                .adminId(adminId)
                .tokenHash(TwoFactorTokens.hash(rawToken))
                .purpose("LOGIN")
                .domain("ADMIN")
                .expiresAt(Instant.now().plusSeconds(300))
                .attempts(0)
                .build();

        when(challengeRepository.findForUpdate(TwoFactorTokens.hash(rawToken), "ADMIN"))
                .thenReturn(Optional.of(challenge));
        when(authRepository.findForUpdate(adminId)).thenReturn(Optional.of(config));
        when(recoveryCodeRepository.findByAdminIdAndConsumedAtIsNull(adminId))
                .thenReturn(java.util.List.of(row));
        when(recoveryCodeRepository.consume(eq(row.getId()), any(Instant.class))).thenReturn(1);

        assertThat(service.verifyLoginChallenge(rawToken, recoveryCode, "10.0.0.1"))
                .isEqualTo(adminId);
        assertThat(challenge.getConsumedAt()).isNotNull();
    }

    @Test
    void setupRefusesWhenAlreadyEnabled() {
        String secret = totp.generateSecret();
        PlatformAdminTwoFactorAuth config = PlatformAdminTwoFactorAuth.builder()
                .adminId(adminId)
                .enabled(true)
                .secretCiphertext(cipher.encrypt(secret, "platform-admin:" + adminId))
                .build();
        when(authRepository.findForUpdate(adminId)).thenReturn(Optional.of(config));

        assertThatThrownBy(() -> service.setup(adminId, "admin@school.test"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
                .isEqualTo(409);
    }

    @Test
    void disableInvalidatesAdminRecoveryCodes() {
        String secret = totp.generateSecret();
        PlatformAdminTwoFactorAuth config = PlatformAdminTwoFactorAuth.builder()
                .adminId(adminId)
                .enabled(true)
                .secretCiphertext(cipher.encrypt(secret, "platform-admin:" + adminId))
                .build();
        com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin admin =
                com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin.builder()
                        .id(adminId)
                        .email("admin@school.test")
                        .passwordHash(passwordEncoder.encode("correct-password"))
                        .status("ACTIVE")
                        .firstName("Platform")
                        .lastName("Admin")
                        .build();

        when(authRepository.findForUpdate(adminId)).thenReturn(Optional.of(config));
        when(adminRepository.findById(adminId)).thenReturn(Optional.of(admin));

        service.disable(adminId, "correct-password",
                totp.codeForStep(secret, totp.currentStep()), "10.0.0.1");

        verify(challengeRepository).invalidateActive(eq(adminId), eq("LOGIN"), any(Instant.class));
        verify(recoveryCodeRepository).deleteAllForAdmin(adminId);
        verify(authRepository).delete(config);
    }
}
