package com.empuci.school_mgt_system.modules.careers.candidate.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformThemeResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
import com.empuci.school_mgt_system.modules.careers.candidate.dto.request.*;
import com.empuci.school_mgt_system.modules.careers.candidate.dto.response.CareerCandidateAuthResponse;
import com.empuci.school_mgt_system.modules.careers.candidate.dto.response.CareerCandidateMessageResponse;
import com.empuci.school_mgt_system.modules.careers.candidate.dto.response.CareerCandidateProfileResponse;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.*;
import com.empuci.school_mgt_system.modules.careers.candidate.repository.*;
import com.empuci.school_mgt_system.modules.careers.candidate.security.CareerCandidateJwtService;
import com.empuci.school_mgt_system.security.ratelimit.RateLimitBucketStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class CareerCandidateAuthService {

    private static final Duration EMAIL_VERIFICATION_TTL = Duration.ofHours(24);
    private static final Duration PASSWORD_RESET_TTL = Duration.ofMinutes(30);
    private static final String GENERIC_FORGOT_MESSAGE = "If an account exists for that email, a password reset link has been sent.";

    private final CareerCandidateAccountRepository accountRepository;
    private final CareerCandidateProfileRepository profileRepository;
    private final CareerCandidateEmailVerificationTokenRepository emailVerificationTokenRepository;
    private final CareerCandidatePasswordResetTokenRepository passwordResetTokenRepository;
    private final CareerCandidateRefreshTokenRepository refreshTokenRepository;
    private final CareerCandidateRefreshTokenRevocationService revocationService;
    private final PasswordEncoder passwordEncoder;
    private final CareerCandidateJwtService jwtService;
    private final NotificationService notificationService;
    private final PlatformThemeService platformThemeService;
    private final RateLimitBucketStore rateLimitBucketStore;

    @Value("${app.portal.base-url:}")
    private String portalBaseUrl;
    @Value("${app.portal.frontend-path:/login}")
    private String frontendPath;

    @Transactional
    public CareerCandidateMessageResponse register(CareerCandidateRegisterRequest request, String clientIp) {
        String email = normalizeEmail(request.email());
        enforceRateLimit("careers-register", clientIp, email, 10, Duration.ofMinutes(10), 5, Duration.ofMinutes(10));

        if (accountRepository.existsByEmailNormalized(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }

        CareerCandidateAccount account = CareerCandidateAccount.builder()
                .emailNormalized(email)
                .passwordHash(passwordEncoder.encode(request.password()))
                .firstName(request.firstName().trim())
                .lastName(request.lastName().trim())
                .phone(request.phone())
                .active(true)
                .build();
        account = accountRepository.save(account);
        profileRepository.save(CareerCandidateProfile.builder().candidate(account).build());
        issueVerificationToken(account);
        return new CareerCandidateMessageResponse("Registration successful. Please verify your email before signing in.");
    }

    @Transactional
    public CareerCandidateMessageResponse verifyEmail(CareerCandidateVerifyEmailRequest request, String clientIp) {
        enforceRateLimitByToken("careers-verify-email", clientIp, request.token(), 30, Duration.ofMinutes(10), 10, Duration.ofMinutes(10));
        String hash = jwtService.hashToken(request.token());
        CareerCandidateEmailVerificationToken token = emailVerificationTokenRepository.findByTokenHashAndConsumedAtIsNull(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired verification link."));
        if (token.getExpiresAt().isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired verification link.");
        }
        CareerCandidateAccount account = token.getCandidate();
        Instant now = Instant.now();
        account.setEmailVerifiedAt(now);
        accountRepository.save(account);
        consumeEmailVerificationTokens(account.getId(), now);
        return new CareerCandidateMessageResponse("Email verified. You can now sign in.");
    }

    @Transactional
    public CareerCandidateAuthResponse login(CareerCandidateLoginRequest request, String deviceInfo, String clientIp) {
        String email = normalizeEmail(request.email());
        enforceRateLimit("careers-login", clientIp, email, 20, Duration.ofMinutes(10), 10, Duration.ofMinutes(10));

        CareerCandidateAccount account = accountRepository.findByEmailNormalized(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password."));
        if (!account.isActive() || !passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }
        if (account.getEmailVerifiedAt() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Please verify your email before signing in.");
        }
        return issueSession(account, deviceInfo);
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public CareerCandidateAuthResponse refresh(CareerCandidateRefreshRequest request, String deviceInfo, String clientIp) {
        enforceRateLimitByToken("careers-refresh", clientIp, request.refreshToken(), 60, Duration.ofMinutes(10), 30, Duration.ofMinutes(10));
        String hash = jwtService.hashToken(request.refreshToken());
        CareerCandidateRefreshToken existing = refreshTokenRepository.findByTokenHashForUpdate(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token."));

        if (existing.isRevoked()) {
            revocationService.revokeFamily(existing.getTokenFamily());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token has been revoked.");
        }
        if (existing.isExpired()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token has expired.");
        }

        CareerCandidateAccount account = existing.getCandidate();
        if (!account.isActive() || account.getEmailVerifiedAt() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is not active.");
        }

        String raw = jwtService.generateRefreshTokenValue();
        CareerCandidateRefreshToken next = CareerCandidateRefreshToken.builder()
                .candidate(account)
                .tokenHash(jwtService.hashToken(raw))
                .tokenFamily(existing.getTokenFamily())
                .issuedAt(Instant.now())
                .expiresAt(jwtService.refreshTokenExpiry())
                .deviceInfo(truncate(deviceInfo, 255))
                .build();
        refreshTokenRepository.save(next);

        existing.setRevokedAt(Instant.now());
        existing.setReplacedByToken(next);
        refreshTokenRepository.save(existing);

        String accessToken = jwtService.generateAccessToken(account);
        CareerCandidateProfile profile = profileRepository.findByCandidateId(account.getId()).orElse(null);
        return new CareerCandidateAuthResponse(accessToken, raw, jwtService.accessExpirationSeconds(), toProfile(account, profile));
    }

    @Transactional
    public void logout(CareerCandidateRefreshRequest request) {
        if (request == null || request.refreshToken() == null || request.refreshToken().isBlank()) return;
        String hash = jwtService.hashToken(request.refreshToken());
        refreshTokenRepository.findByTokenHash(hash).ifPresent(token -> {
            revocationService.revokeFamily(token.getTokenFamily());
        });
    }

    @Transactional
    public CareerCandidateMessageResponse forgotPassword(CareerCandidateForgotPasswordRequest request, String clientIp) {
        String email = normalizeEmail(request.email());
        enforceRateLimit("careers-forgot", clientIp, email, 10, Duration.ofMinutes(10), 5, Duration.ofMinutes(10));

        accountRepository.findByEmailNormalized(email).ifPresent(account -> {
            consumePasswordResetTokens(account.getId(), Instant.now());
            String raw = UUID.randomUUID() + "-" + UUID.randomUUID();
            passwordResetTokenRepository.save(CareerCandidatePasswordResetToken.builder()
                    .candidate(account)
                    .tokenHash(jwtService.hashToken(raw))
                    .expiresAt(Instant.now().plus(PASSWORD_RESET_TTL))
                    .build());
            sendPasswordResetEmail(account, raw);
        });
        return new CareerCandidateMessageResponse(GENERIC_FORGOT_MESSAGE);
    }

    @Transactional
    public CareerCandidateMessageResponse resetPassword(CareerCandidateResetPasswordRequest request, String clientIp) {
        enforceRateLimitByToken("careers-reset-password", clientIp, request.token(), 20, Duration.ofMinutes(10), 10, Duration.ofMinutes(10));
        String hash = jwtService.hashToken(request.token());
        CareerCandidatePasswordResetToken token = passwordResetTokenRepository.findByTokenHashAndConsumedAtIsNull(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired reset link."));
        if (token.getExpiresAt().isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired reset link.");
        }
        CareerCandidateAccount account = token.getCandidate();
        account.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        accountRepository.save(account);

        Instant now = Instant.now();
        consumePasswordResetTokens(account.getId(), now);
        refreshTokenRepository.revokeAllForCandidate(account.getId(), now);
        return new CareerCandidateMessageResponse("Password reset successful. Please sign in.");
    }

    @Transactional(readOnly = true)
    public CareerCandidateProfileResponse me(UUID candidateId) {
        CareerCandidateAccount account = loadAccount(candidateId);
        CareerCandidateProfile profile = profileRepository.findByCandidateId(candidateId).orElse(null);
        return toProfile(account, profile);
    }

    @Transactional
    public CareerCandidateProfileResponse updateProfile(UUID candidateId, CareerCandidateProfileUpdateRequest request) {
        CareerCandidateAccount account = loadAccount(candidateId);
        if (request.phone() != null) {
            account.setPhone(request.phone().isBlank() ? null : request.phone().trim());
        }
        accountRepository.save(account);
        CareerCandidateProfile profile = profileRepository.findByCandidateId(candidateId)
                .orElseGet(() -> profileRepository.save(CareerCandidateProfile.builder().candidate(account).build()));
        if (request.headline() != null) profile.setHeadline(blankToNull(request.headline()));
        if (request.location() != null) profile.setLocation(blankToNull(request.location()));
        if (request.bio() != null) profile.setBio(blankToNull(request.bio()));
        profileRepository.save(profile);
        return toProfile(account, profile);
    }

    private CareerCandidateAccount loadAccount(UUID candidateId) {
        return accountRepository.findById(candidateId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account not found."));
    }

    private CareerCandidateAuthResponse issueSession(CareerCandidateAccount account, String deviceInfo) {
        String raw = jwtService.generateRefreshTokenValue();
        CareerCandidateRefreshToken entity = CareerCandidateRefreshToken.builder()
                .candidate(account)
                .tokenHash(jwtService.hashToken(raw))
                .tokenFamily(UUID.randomUUID())
                .issuedAt(Instant.now())
                .expiresAt(jwtService.refreshTokenExpiry())
                .deviceInfo(truncate(deviceInfo, 255))
                .build();
        refreshTokenRepository.save(entity);
        String accessToken = jwtService.generateAccessToken(account);
        CareerCandidateProfile profile = profileRepository.findByCandidateId(account.getId()).orElse(null);
        return new CareerCandidateAuthResponse(accessToken, raw, jwtService.accessExpirationSeconds(), toProfile(account, profile));
    }

    private void issueVerificationToken(CareerCandidateAccount account) {
        consumeEmailVerificationTokens(account.getId(), Instant.now());
        String raw = UUID.randomUUID() + "-" + UUID.randomUUID();
        emailVerificationTokenRepository.save(CareerCandidateEmailVerificationToken.builder()
                .candidate(account)
                .tokenHash(jwtService.hashToken(raw))
                .expiresAt(Instant.now().plus(EMAIL_VERIFICATION_TTL))
                .build());
        sendVerificationEmail(account, raw);
    }

    private void consumeEmailVerificationTokens(UUID candidateId, Instant when) {
        List<CareerCandidateEmailVerificationToken> tokens = emailVerificationTokenRepository.findByCandidateIdAndConsumedAtIsNull(candidateId);
        for (CareerCandidateEmailVerificationToken t : tokens) t.setConsumedAt(when);
        if (!tokens.isEmpty()) emailVerificationTokenRepository.saveAll(tokens);
    }

    private void consumePasswordResetTokens(UUID candidateId, Instant when) {
        List<CareerCandidatePasswordResetToken> tokens = passwordResetTokenRepository.findByCandidateIdAndConsumedAtIsNull(candidateId);
        for (CareerCandidatePasswordResetToken t : tokens) t.setConsumedAt(when);
        if (!tokens.isEmpty()) passwordResetTokenRepository.saveAll(tokens);
    }

    private void sendVerificationEmail(CareerCandidateAccount account, String rawToken) {
        PlatformThemeResponse theme = platformThemeService.getTheme();
        Map<String, Object> vars = new HashMap<>();
        vars.put("productName", theme.productName());
        vars.put("firstName", account.getFirstName());
        vars.put("verificationUrl", frontendBase() + "/careers/verify-email?token=" + rawToken);
        vars.put("expiryHours", 24);
        dispatchAfterCommit(account.getEmailNormalized(), EmailContext.CAREER_CANDIDATE_EMAIL_VERIFICATION, vars);
    }

    private void sendPasswordResetEmail(CareerCandidateAccount account, String rawToken) {
        PlatformThemeResponse theme = platformThemeService.getTheme();
        Map<String, Object> vars = new HashMap<>();
        vars.put("productName", theme.productName());
        vars.put("firstName", account.getFirstName());
        vars.put("resetPasswordUrl", frontendBase() + "/careers/reset-password?token=" + rawToken);
        vars.put("expiryMinutes", 30);
        dispatchAfterCommit(account.getEmailNormalized(), EmailContext.CAREER_CANDIDATE_PASSWORD_RESET, vars);
    }

    private void dispatchAfterCommit(String email, EmailContext context, Map<String, Object> vars) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    notificationService.sendEmailNotification(new NotificationModel(email, context, null, vars), null);
                } catch (Exception ex) {
                    log.error("Failed to send careers email {} to candidate", context, ex);
                }
            }
        });
    }

    private String frontendBase() {
        String base = portalBaseUrl == null ? "" : portalBaseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base;
    }

    private void enforceRateLimit(String action, String ip, String email, int ipLimit, Duration ipWindow, int emailLimit, Duration emailWindow) {
        String safeIp = (ip == null || ip.isBlank()) ? "unknown" : ip.trim();
        String safeEmail = email == null ? "unknown" : email.toLowerCase(Locale.ROOT);
        var decision = rateLimitBucketStore.consume(List.of(
                new RateLimitBucketStore.Bucket(action + ":ip:" + safeIp, ipLimit, ipWindow),
                new RateLimitBucketStore.Bucket(action + ":email:" + safeEmail, emailLimit, emailWindow)
        ));
        if (!decision.allowed()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please try again later.");
        }
    }

    private void enforceRateLimitByToken(String action, String ip, String token, int ipLimit, Duration ipWindow, int tokenLimit, Duration tokenWindow) {
        String safeIp = (ip == null || ip.isBlank()) ? "unknown" : ip.trim();
        String tokenKey = (token == null || token.isBlank()) ? "missing" : jwtService.hashToken(token);
        var decision = rateLimitBucketStore.consume(List.of(
                new RateLimitBucketStore.Bucket(action + ":ip:" + safeIp, ipLimit, ipWindow),
                new RateLimitBucketStore.Bucket(action + ":token:" + tokenKey, tokenLimit, tokenWindow)
        ));
        if (!decision.allowed()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please try again later.");
        }
    }

    private CareerCandidateProfileResponse toProfile(CareerCandidateAccount account, CareerCandidateProfile profile) {
        return new CareerCandidateProfileResponse(
                account.getId(),
                account.getEmailNormalized(),
                account.getFirstName(),
                account.getLastName(),
                account.getPhone(),
                profile == null ? null : profile.getHeadline(),
                profile == null ? null : profile.getLocation(),
                profile == null ? null : profile.getBio(),
                account.getEmailVerifiedAt() != null
        );
    }

    private static String blankToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String normalizeEmail(String email) {
        if (email == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is required.");
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }
}
