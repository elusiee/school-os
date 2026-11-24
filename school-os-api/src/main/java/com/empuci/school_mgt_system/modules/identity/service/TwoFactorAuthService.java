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
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorStatusResponse;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserTwoFactorAuth;
import com.empuci.school_mgt_system.modules.identity.entity.UserTwoFactorChallenge;
import com.empuci.school_mgt_system.modules.identity.entity.UserTwoFactorRecoveryCode;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserTwoFactorAuthRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserTwoFactorChallengeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserTwoFactorRecoveryCodeRepository;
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
 * School-user TOTP lifecycle. All persistence goes through the school
 * datasource; platform-admin state lives in a separate service and table set.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TwoFactorAuthService {

    private static final String ACTION_ENROLL = "2fa-enroll";
    private static final String ACTION_DISABLE = "2fa-disable";
    private static final String ACTION_RECOVERY = "2fa-recovery";
    private static final String ACTION_LOGIN = "2fa-login";
    private static final String ACTION_LOGIN_ACCOUNT = "2fa-login-account";
    private static final String ACTION_STEP_UP = "2fa-step-up";

    private final UserTwoFactorAuthRepository authRepository;
    private final UserTwoFactorRecoveryCodeRepository recoveryCodeRepository;
    private final UserTwoFactorChallengeRepository challengeRepository;
    private final UserRepository userRepository;
    private final TwoFactorSecretCipher cipher;
    private final TotpService totp;
    private final RecoveryCodeService recoveryCodes;
    private final TwoFactorAttemptGuard attempts;
    private final TwoFactorProperties properties;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public boolean isEnabled(UUID userId, UUID organizationId) {
        if (!properties.isEnabled() || userId == null || organizationId == null) {
            return false;
        }
        return authRepository.findByUserIdAndOrganizationId(userId, organizationId)
                .map(this::active)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public TwoFactorStatusResponse status(UUID userId, UUID organizationId) {
        UserTwoFactorAuth config = authRepository
                .findByUserIdAndOrganizationId(userId, organizationId)
                .orElse(null);

        boolean enabled = active(config);
        boolean pending = !enabled
                && config != null
                && config.getPendingSecretCiphertext() != null
                && config.getPendingExpiresAt() != null
                && config.getPendingExpiresAt().isAfter(Instant.now());

        int remaining = enabled
                ? (int) recoveryCodeRepository.countByUserIdAndConsumedAtIsNull(userId)
                : 0;

        return new TwoFactorStatusResponse(
                properties.isEnabled() && enabled,
                pending,
                enabled ? config.getEnabledAt() : null,
                remaining,
                false);
    }

    @Transactional
    public TwoFactorSetupResponse setup(UUID userId, UUID organizationId, String accountName) {
        ensureAvailable();

        UserTwoFactorAuth config = authRepository.findForUpdate(userId, organizationId)
                .orElseGet(() -> UserTwoFactorAuth.builder()
                        .userId(userId)
                        .organizationId(organizationId)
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
        config.setPendingSecretCiphertext(cipher.encrypt(secret, aad(userId)));
        config.setPendingExpiresAt(Instant.now().plusSeconds(ttl));
        authRepository.save(config);

        return new TwoFactorSetupResponse(
                secret,
                totp.provisioningUri(accountName, secret),
                properties.getIssuer(),
                accountName,
                ttl);
    }

    @Transactional
    public TwoFactorRecoveryCodesResponse confirmEnrollment(UUID userId, UUID organizationId,
                                                            String code, String clientIp) {
        ensureAvailable();
        String attemptKey = attemptKey(ACTION_ENROLL, userId, clientIp);
        attempts.checkAllowed(attemptKey);

        UserTwoFactorAuth config = authRepository.findForUpdate(userId, organizationId)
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
            secret = cipher.decrypt(config.getPendingSecretCiphertext(), aad(userId));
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

        List<String> codes = issueRecoveryCodes(userId);
        attempts.clear(attemptKey);
        log.info("Two-factor authentication enabled for school user {}", userId);
        return new TwoFactorRecoveryCodesResponse(codes);
    }

    /**
     * Re-authenticates the signed-in school user for a sensitive action.
     *
     * <p>The password is always required. A second factor is required only when the user has
     * enrolled; the same generic answer is returned for a wrong password and a wrong code so the
     * two cannot be probed apart. Attempts are throttled per user, IP and action so one endpoint
     * cannot be used to brute-force another action's limit.</p>
     *
     * @param action short, stable label (for example {@code "school-deletion"})
     */
    @Transactional
    public void verifyStepUp(UUID userId, UUID organizationId, String password, String code,
                             String action, String clientIp) {
        if (userId == null || organizationId == null) {
            throw invalidCode();
        }

        String attemptKey = attemptKey(
                ACTION_STEP_UP + ":" + (action == null || action.isBlank() ? "generic" : action),
                userId, clientIp);
        attempts.checkAllowed(attemptKey);

        User user = userRepository.findByOrganizationIdAndId(organizationId, userId)
                .orElseThrow(this::invalidCode);

        boolean passwordMatches = password != null && !password.isBlank()
                && passwordEncoder.matches(password, user.getPasswordHash());
        if (!passwordMatches) {
            attempts.recordFailure(attemptKey);
            throw stepUpFailed();
        }

        // When the school-wide feature flag is off, enrolled users must never be locked out of an
        // action that only needs their password.
        UserTwoFactorAuth config = properties.isEnabled()
                ? authRepository.findForUpdate(userId, organizationId).orElse(null)
                : null;
        if (active(config)
                && (code == null || code.isBlank() || !consumeSecondFactor(userId, config, code))) {
            attempts.recordFailure(attemptKey);
            throw stepUpFailed();
        }

        attempts.clear(attemptKey);
    }

    @Transactional
    public void disable(UUID userId, UUID organizationId, String password, String code,
                        String clientIp) {
        ensureAvailable();
        String attemptKey = attemptKey(ACTION_DISABLE, userId, clientIp);
        attempts.checkAllowed(attemptKey);

        UserTwoFactorAuth config = authRepository.findForUpdate(userId, organizationId)
                .orElseThrow(this::notEnabled);
        if (!active(config)) {
            throw notEnabled();
        }

        User user = userRepository.findByOrganizationIdAndId(organizationId, userId)
                .orElseThrow(this::invalidCode);

        if (!passwordEncoder.matches(password, user.getPasswordHash())
                || !consumeSecondFactor(userId, config, code)) {
            attempts.recordFailure(attemptKey);
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid password or verification code.");
        }

        challengeRepository.invalidateActive(
                userId, UserTwoFactorChallenge.PURPOSE_LOGIN, Instant.now());
        recoveryCodeRepository.deleteAllForUser(userId);
        authRepository.delete(config);

        attempts.clear(attemptKey);
        log.info("Two-factor authentication disabled for school user {}", userId);
    }

    @Transactional
    public TwoFactorRecoveryCodesResponse regenerateRecoveryCodes(UUID userId,
                                                                  UUID organizationId,
                                                                  String code,
                                                                  String clientIp) {
        ensureAvailable();
        String attemptKey = attemptKey(ACTION_RECOVERY, userId, clientIp);
        attempts.checkAllowed(attemptKey);

        UserTwoFactorAuth config = authRepository.findForUpdate(userId, organizationId)
                .orElseThrow(this::notEnabled);
        if (!active(config)) {
            throw notEnabled();
        }

        if (!consumeSecondFactor(userId, config, code)) {
            attempts.recordFailure(attemptKey);
            throw invalidCode();
        }

        List<String> codes = issueRecoveryCodes(userId);
        attempts.clear(attemptKey);
        log.info("Recovery codes regenerated for school user {}", userId);
        return new TwoFactorRecoveryCodesResponse(codes);
    }

    @Transactional
    public TwoFactorChallengeResponse createLoginChallenge(UUID userId, UUID organizationId) {
        ensureAvailable();

        UserTwoFactorAuth config = authRepository
                .findByUserIdAndOrganizationId(userId, organizationId)
                .orElseThrow(this::notEnabled);
        if (!active(config)) {
            throw notEnabled();
        }

        Instant now = Instant.now();
        challengeRepository.invalidateActive(
                userId, UserTwoFactorChallenge.PURPOSE_LOGIN, now);

        long ttl = challengeTtlSeconds();
        String rawToken = TwoFactorTokens.newChallengeToken();

        UserTwoFactorChallenge challenge = UserTwoFactorChallenge.builder()
                .userId(userId)
                .organizationId(organizationId)
                .tokenHash(TwoFactorTokens.hash(rawToken))
                .purpose(UserTwoFactorChallenge.PURPOSE_LOGIN)
                .domain(UserTwoFactorChallenge.DOMAIN_SCHOOL)
                .expiresAt(now.plusSeconds(ttl))
                .attempts(0)
                .build();
        challengeRepository.save(challenge);

        return new TwoFactorChallengeResponse(true, rawToken, ttl);
    }

    /**
     * Validates and consumes a login challenge. The tenant id is supplied by
     * the caller from the URL slug and must match the challenge row.
     *
     * @return the authenticated school user id
     */
    @Transactional
    public UUID verifyLoginChallenge(String rawToken, String code,
                                     UUID expectedOrganizationId, String clientIp) {
        ensureAvailable();

        if (rawToken == null || rawToken.isBlank() || code == null || code.isBlank()) {
            throw invalidChallenge();
        }

        UserTwoFactorChallenge challenge = challengeRepository
                .findForUpdate(TwoFactorTokens.hash(rawToken), UserTwoFactorChallenge.DOMAIN_SCHOOL)
                .orElseThrow(this::invalidChallenge);

        Instant now = Instant.now();
        if (challenge.getConsumedAt() != null
                || !UserTwoFactorChallenge.PURPOSE_LOGIN.equals(challenge.getPurpose())
                || !challenge.getExpiresAt().isAfter(now)) {
            throw invalidChallenge();
        }

        if (expectedOrganizationId == null
                || !expectedOrganizationId.equals(challenge.getOrganizationId())) {
            throw invalidChallenge();
        }

        String accountKey = attemptKey(ACTION_LOGIN_ACCOUNT, challenge.getUserId(), null);
        String ipKey = attemptKey(ACTION_LOGIN, challenge.getUserId(), clientIp);
        attempts.checkAllowed(accountKey);
        attempts.checkAllowed(ipKey);

        UserTwoFactorAuth config = authRepository
                .findForUpdate(challenge.getUserId(), challenge.getOrganizationId())
                .orElse(null);
        if (!active(config)) {
            throw invalidChallenge();
        }

        if (!consumeSecondFactor(challenge.getUserId(), config, code)) {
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
        return challenge.getUserId();
    }

    private boolean consumeSecondFactor(UUID userId, UserTwoFactorAuth config, String code) {
        if (config == null || config.getSecretCiphertext() == null) {
            return false;
        }

        String secret;
        try {
            secret = cipher.decrypt(config.getSecretCiphertext(), aad(userId));
        } catch (IllegalStateException ex) {
            log.warn("Two-factor secret could not be decrypted for school user {}", userId);
            return false;
        }

        OptionalLong matched = verifyTotp(secret, code, config.getLastAcceptedTimeStep());
        if (matched.isPresent()) {
            config.setLastAcceptedTimeStep(matched.getAsLong());
            authRepository.save(config);
            return true;
        }

        return consumeRecoveryCode(userId, code);
    }

    private boolean consumeRecoveryCode(UUID userId, String code) {
        if (!recoveryCodes.looksLikeRecoveryCode(code)) {
            return false;
        }

        List<UserTwoFactorRecoveryCode> rows =
                recoveryCodeRepository.findByUserIdAndConsumedAtIsNull(userId);
        Instant now = Instant.now();

        for (UserTwoFactorRecoveryCode row : rows) {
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

    private List<String> issueRecoveryCodes(UUID userId) {
        recoveryCodeRepository.deleteAllForUser(userId);
        int count = Math.min(20, Math.max(1, properties.getRecoveryCodeCount()));
        List<String> codes = recoveryCodes.generate(count);
        Instant now = Instant.now();

        List<UserTwoFactorRecoveryCode> rows = codes.stream()
                .map(code -> {
                    String salt = recoveryCodes.newSalt();
                    return UserTwoFactorRecoveryCode.builder()
                            .userId(userId)
                            .salt(salt)
                            .codeHash(recoveryCodes.hash(code, salt))
                            .createdAt(now)
                            .build();
                })
                .toList();

        recoveryCodeRepository.saveAll(rows);
        return codes;
    }

    private boolean active(UserTwoFactorAuth config) {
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

    private String aad(UUID userId) {
        return "school-user:" + userId;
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
