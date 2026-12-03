package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.common.twofactor.RecoveryCodeService;
import com.empuci.school_mgt_system.common.twofactor.TotpService;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorAttemptGuard;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorProperties;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorSecretCipher;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorTokens;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorChallengeResponse;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorRecoveryCodesResponse;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorSetupResponse;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorStatusResponse;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdminChallenge;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdminRecoveryCode;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdminTwoFactorAuth;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminChallengeRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminRecoveryCodeRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminTwoFactorAuthRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * Platform-admin TOTP lifecycle. All writes use the admin transaction manager
 * and the admin datasource; nothing here can touch school data.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdminTwoFactorAuthService {

    private static final String ACTION_ENROLL = "admin-2fa-enroll";
    private static final String ACTION_DISABLE = "admin-2fa-disable";
    private static final String ACTION_RECOVERY = "admin-2fa-recovery";
    private static final String ACTION_LOGIN = "admin-2fa-login";
    private static final String ACTION_LOGIN_ACCOUNT = "admin-2fa-login-account";

    private final PlatformAdminTwoFactorAuthRepository authRepository;
    private final PlatformAdminRecoveryCodeRepository recoveryCodeRepository;
    private final PlatformAdminChallengeRepository challengeRepository;
    private final PlatformAdminRepository adminRepository;
    private final TwoFactorSecretCipher cipher;
    private final TotpService totp;
    private final RecoveryCodeService recoveryCodes;
    private final TwoFactorAttemptGuard attempts;
    private final TwoFactorProperties properties;
    private final PasswordEncoder passwordEncoder;

    @Transactional(transactionManager = "adminTransactionManager", readOnly = true)
    public boolean isEnabled(UUID adminId) {
        if (!properties.isEnabled() || adminId == null) {
            return false;
        }
        return authRepository.findByAdminId(adminId)
                .map(this::active)
                .orElse(false);
    }

    @Transactional(transactionManager = "adminTransactionManager", readOnly = true)
    public TwoFactorStatusResponse status(UUID adminId) {
        PlatformAdminTwoFactorAuth config = authRepository.findByAdminId(adminId).orElse(null);
        boolean enabled = active(config);
        boolean pending = !enabled
                && config != null
                && config.getPendingSecretCiphertext() != null
                && config.getPendingExpiresAt() != null
                && config.getPendingExpiresAt().isAfter(Instant.now());

        int remaining = enabled
                ? (int) recoveryCodeRepository.countByAdminIdAndConsumedAtIsNull(adminId)
                : 0;

        return new TwoFactorStatusResponse(
                properties.isEnabled() && enabled,
                pending,
                enabled ? config.getEnabledAt() : null,
                remaining,
                properties.isAdminRequired() && !enabled);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public TwoFactorSetupResponse setup(UUID adminId, String accountName) {
        ensureAvailable();

        PlatformAdminTwoFactorAuth config = authRepository.findForUpdate(adminId)
                .orElseGet(() -> PlatformAdminTwoFactorAuth.builder()
                        .adminId(adminId)
                        .build());

        if (active(config)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Two-factor authentication is already enabled.");
        }

        String secret = totp.generateSecret();
        long ttl = enrollmentTtlSeconds();

        config.setSecretCiphertext(null);
        config.setLastAcceptedTimeStep(null);
        config.setEnabled(false);
        config.setPendingSecretCiphertext(cipher.encrypt(secret, aad(adminId)));
        config.setPendingExpiresAt(Instant.now().plusSeconds(ttl));
        authRepository.save(config);

        return new TwoFactorSetupResponse(
                secret,
                totp.provisioningUri(accountName, secret),
                properties.getIssuer(),
                accountName,
                ttl);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public TwoFactorRecoveryCodesResponse confirmEnrollment(UUID adminId, String code,
                                                            String clientIp) {
        ensureAvailable();
        String attemptKey = attemptKey(ACTION_ENROLL, adminId, clientIp);
        attempts.checkAllowed(attemptKey);

        PlatformAdminTwoFactorAuth config = authRepository.findForUpdate(adminId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Start two-factor setup first."));

        if (active(config)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Two-factor authentication is already enabled.");
        }

        if (config.getPendingSecretCiphertext() == null
                || config.getPendingExpiresAt() == null
                || !config.getPendingExpiresAt().isAfter(Instant.now())) {
            config.setPendingSecretCiphertext(null);
            config.setPendingExpiresAt(null);
            authRepository.save(config);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "The enrollment has expired. Start again.");
        }

        String secret;
        try {
            secret = cipher.decrypt(config.getPendingSecretCiphertext(), aad(adminId));
        } catch (IllegalStateException ex) {
            config.setPendingSecretCiphertext(null);
            config.setPendingExpiresAt(null);
            authRepository.save(config);
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The enrollment is no longer valid. Start again.");
        }
        OptionalLong matched = verifyTotp(secret, code, null);
        if (matched.isEmpty()) {
            attempts.recordFailure(attemptKey);
            throw invalidCode();
        }

        config.setSecretCiphertext(config.getPendingSecretCiphertext());
        config.setPendingSecretCiphertext(null);
        config.setPendingExpiresAt(null);
        config.setEnabled(true);
        config.setEnabledAt(Instant.now());
        config.setLastAcceptedTimeStep(matched.getAsLong());
        authRepository.save(config);

        List<String> codes = issueRecoveryCodes(adminId);
        attempts.clear(attemptKey);
        log.info("Two-factor authentication enabled for platform admin {}", adminId);
        return new TwoFactorRecoveryCodesResponse(codes);
    }

    /**
     * Re-authenticates a platform administrator before a dangerous tenant operation.
     *
     * <p>The password is always required; the second factor only when the administrator has
     * enrolled. A wrong password and a wrong code return the same generic 401. Attempts are kept
     * per admin, IP and action so one guarded endpoint cannot exhaust another's budget.</p>
     */
    @Transactional(transactionManager = "adminTransactionManager")
    public void verifyStepUp(UUID adminId, String password, String code, String action,
                             String clientIp) {
        if (adminId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Invalid password or verification code.");
        }

        String attemptKey = attemptKey(
                "admin-step-up:" + (action == null || action.isBlank() ? "generic" : action),
                adminId, clientIp);
        attempts.checkAllowed(attemptKey);

        PlatformAdmin admin = adminRepository.findById(adminId)
                .orElseThrow(this::invalidChallenge);

        boolean passwordMatches = password != null && !password.isBlank()
                && passwordEncoder.matches(password, admin.getPasswordHash());
        if (!passwordMatches) {
            attempts.recordFailure(attemptKey);
            throw stepUpFailed();
        }

        PlatformAdminTwoFactorAuth config = properties.isEnabled()
                ? authRepository.findForUpdate(adminId).orElse(null)
                : null;
        if (active(config)
                && (code == null || code.isBlank() || !consumeSecondFactor(adminId, config, code))) {
            attempts.recordFailure(attemptKey);
            throw stepUpFailed();
        }

        attempts.clear(attemptKey);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void disable(UUID adminId, String password, String code, String clientIp) {
        ensureAvailable();
        String attemptKey = attemptKey(ACTION_DISABLE, adminId, clientIp);
        attempts.checkAllowed(attemptKey);

        PlatformAdminTwoFactorAuth config = authRepository.findForUpdate(adminId)
                .orElseThrow(this::notEnabled);
        if (!active(config)) {
            throw notEnabled();
        }

        PlatformAdmin admin = adminRepository.findById(adminId)
                .orElseThrow(this::invalidCode);

        if (!passwordEncoder.matches(password, admin.getPasswordHash())
                || !consumeSecondFactor(adminId, config, code)) {
            attempts.recordFailure(attemptKey);
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid password or verification code.");
        }

        challengeRepository.invalidateActive(
                adminId, PlatformAdminChallenge.PURPOSE_LOGIN, Instant.now());
        recoveryCodeRepository.deleteAllForAdmin(adminId);
        authRepository.delete(config);

        attempts.clear(attemptKey);
        log.info("Two-factor authentication disabled for platform admin {}", adminId);
    }

    /**
     * Platform-admin override: clears another administrator's 2FA without needing
     * their password or second factor. Intended for lost devices/codes recovery.
     */
    @Transactional(transactionManager = "adminTransactionManager")
    public void resetForAdmin(UUID adminId) {
        if (adminRepository.findById(adminId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Platform admin not found");
        }
        challengeRepository.invalidateActive(
                adminId, PlatformAdminChallenge.PURPOSE_LOGIN, Instant.now());
        recoveryCodeRepository.deleteAllForAdmin(adminId);
        authRepository.findForUpdate(adminId).ifPresent(authRepository::delete);
        log.info("Two-factor authentication reset by platform administrator for admin {}", adminId);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public TwoFactorRecoveryCodesResponse regenerateRecoveryCodes(UUID adminId, String code,
                                                                  String clientIp) {
        ensureAvailable();
        String attemptKey = attemptKey(ACTION_RECOVERY, adminId, clientIp);
        attempts.checkAllowed(attemptKey);

        PlatformAdminTwoFactorAuth config = authRepository.findForUpdate(adminId)
                .orElseThrow(this::notEnabled);
        if (!active(config)) {
            throw notEnabled();
        }

        if (!consumeSecondFactor(adminId, config, code)) {
            attempts.recordFailure(attemptKey);
            throw invalidCode();
        }

        List<String> codes = issueRecoveryCodes(adminId);
        attempts.clear(attemptKey);
        log.info("Recovery codes regenerated for platform admin {}", adminId);
        return new TwoFactorRecoveryCodesResponse(codes);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public TwoFactorChallengeResponse createLoginChallenge(UUID adminId) {
        ensureAvailable();

        PlatformAdminTwoFactorAuth config = authRepository.findByAdminId(adminId)
                .orElseThrow(this::notEnabled);
        if (!active(config)) {
            throw notEnabled();
        }

        Instant now = Instant.now();
        challengeRepository.invalidateActive(
                adminId, PlatformAdminChallenge.PURPOSE_LOGIN, now);

        long ttl = challengeTtlSeconds();
        String rawToken = TwoFactorTokens.newChallengeToken();

        PlatformAdminChallenge challenge = PlatformAdminChallenge.builder()
                .adminId(adminId)
                .tokenHash(TwoFactorTokens.hash(rawToken))
                .purpose(PlatformAdminChallenge.PURPOSE_LOGIN)
                .domain(PlatformAdminChallenge.DOMAIN_ADMIN)
                .expiresAt(now.plusSeconds(ttl))
                .attempts(0)
                .build();
        challengeRepository.save(challenge);

        return new TwoFactorChallengeResponse(true, rawToken, ttl);
    }

    /**
     * Validates and consumes an admin login challenge.
     *
     * @return the authenticated platform-admin id
     */
    @Transactional(transactionManager = "adminTransactionManager")
    public UUID verifyLoginChallenge(String rawToken, String code, String clientIp) {
        ensureAvailable();

        if (rawToken == null || rawToken.isBlank() || code == null || code.isBlank()) {
            throw invalidChallenge();
        }

        PlatformAdminChallenge challenge = challengeRepository
                .findForUpdate(TwoFactorTokens.hash(rawToken), PlatformAdminChallenge.DOMAIN_ADMIN)
                .orElseThrow(this::invalidChallenge);

        Instant now = Instant.now();
        if (challenge.getConsumedAt() != null
                || !PlatformAdminChallenge.PURPOSE_LOGIN.equals(challenge.getPurpose())
                || !challenge.getExpiresAt().isAfter(now)) {
            throw invalidChallenge();
        }

        String accountKey = attemptKey(ACTION_LOGIN_ACCOUNT, challenge.getAdminId(), null);
        String ipKey = attemptKey(ACTION_LOGIN, challenge.getAdminId(), clientIp);
        attempts.checkAllowed(accountKey);
        attempts.checkAllowed(ipKey);

        PlatformAdminTwoFactorAuth config = authRepository
                .findForUpdate(challenge.getAdminId())
                .orElse(null);
        if (!active(config)) {
            throw invalidChallenge();
        }

        if (!consumeSecondFactor(challenge.getAdminId(), config, code)) {
            challenge.setAttempts(challenge.getAttempts() + 1);
            if (challenge.getAttempts() >= Math.max(1, properties.getMaxAttempts())) {
                challenge.setConsumedAt(now);
            }
            challengeRepository.save(challenge);
            attempts.recordFailure(accountKey);
            attempts.recordFailure(ipKey);
            throw invalidChallenge();
        }

        challenge.setConsumedAt(now);
        challengeRepository.save(challenge);

        attempts.clear(accountKey);
        attempts.clear(ipKey);
        return challenge.getAdminId();
    }

    private boolean consumeSecondFactor(UUID adminId, PlatformAdminTwoFactorAuth config,
                                        String code) {
        if (config == null || config.getSecretCiphertext() == null) {
            return false;
        }

        String secret;
        try {
            secret = cipher.decrypt(config.getSecretCiphertext(), aad(adminId));
        } catch (IllegalStateException ex) {
            log.warn("Two-factor secret could not be decrypted for platform admin {}", adminId);
            return false;
        }

        OptionalLong matched = verifyTotp(secret, code, config.getLastAcceptedTimeStep());
        if (matched.isPresent()) {
            config.setLastAcceptedTimeStep(matched.getAsLong());
            authRepository.save(config);
            return true;
        }

        return consumeRecoveryCode(adminId, code);
    }

    private boolean consumeRecoveryCode(UUID adminId, String code) {
        if (!recoveryCodes.looksLikeRecoveryCode(code)) {
            return false;
        }

        List<PlatformAdminRecoveryCode> rows =
                recoveryCodeRepository.findByAdminIdAndConsumedAtIsNull(adminId);
        Instant now = Instant.now();

        for (PlatformAdminRecoveryCode row : rows) {
            if (recoveryCodes.matches(code, row.getSalt(), row.getCodeHash())) {
                return recoveryCodeRepository.consume(row.getId(), now) == 1;
            }
        }
        return false;
    }

    private OptionalLong verifyTotp(String secret, String code, Long lastAcceptedStep) {
        try {
            return totp.verify(secret, code, lastAcceptedStep);
        } catch (IllegalArgumentException ex) {
            return OptionalLong.empty();
        }
    }

    private List<String> issueRecoveryCodes(UUID adminId) {
        recoveryCodeRepository.deleteAllForAdmin(adminId);
        int count = Math.min(20, Math.max(1, properties.getRecoveryCodeCount()));
        List<String> codes = recoveryCodes.generate(count);
        Instant now = Instant.now();

        List<PlatformAdminRecoveryCode> rows = codes.stream()
                .map(code -> {
                    String salt = recoveryCodes.newSalt();
                    return PlatformAdminRecoveryCode.builder()
                            .adminId(adminId)
                            .salt(salt)
                            .codeHash(recoveryCodes.hash(code, salt))
                            .createdAt(now)
                            .build();
                })
                .toList();

        recoveryCodeRepository.saveAll(rows);
        return codes;
    }

    private boolean active(PlatformAdminTwoFactorAuth config) {
        return config != null
                && config.isEnabled()
                && config.getSecretCiphertext() != null;
    }

    private void ensureAvailable() {
        if (!properties.isEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Two-factor authentication is not available.");
        }
    }

    private String aad(UUID adminId) {
        return "platform-admin:" + adminId;
    }

    private String attemptKey(String action, Object subject, String clientIp) {
        return action + ":" + subject + ":"
                + (clientIp == null || clientIp.isBlank() ? "unknown" : clientIp);
    }

    private long challengeTtlSeconds() {
        return Math.max(60, properties.getChallengeTtlSeconds());
    }

    private long enrollmentTtlSeconds() {
        return Math.max(60, properties.getEnrollmentTtlSeconds());
    }

    private ResponseStatusException invalidChallenge() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Two-factor authentication failed. Sign in again.");
    }

    private ResponseStatusException invalidCode() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid verification code.");
    }

    private ResponseStatusException notEnabled() {
        return new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Two-factor authentication is not enabled.");
    }

    private ResponseStatusException stepUpFailed() {
        return new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Invalid password or verification code.");
    }
}
