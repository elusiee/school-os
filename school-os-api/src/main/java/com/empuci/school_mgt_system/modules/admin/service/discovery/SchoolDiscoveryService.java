package com.empuci.school_mgt_system.modules.admin.service.discovery;

import com.empuci.school_mgt_system.modules.admin.entity.discovery.SchoolDiscoveryChallenge;
import com.empuci.school_mgt_system.modules.admin.entity.discovery.SchoolDiscoverySession;
import com.empuci.school_mgt_system.modules.admin.repository.discovery.SchoolDiscoveryChallengeRepository;
import com.empuci.school_mgt_system.modules.admin.repository.discovery.SchoolDiscoverySessionRepository;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.modules.admin.service.discovery.SchoolDiscoveryEligibilityService.EligibleSchool;
import com.empuci.school_mgt_system.modules.identity.dto.discovery.DiscoveryDtos.*;
import com.empuci.school_mgt_system.security.ratelimit.RateLimitBucketStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Orchestrates email-first school discovery. Authentication itself is untouched:
 * the only thing returned here is a list of schools and signed selection tokens;
 * the selected school's existing login endpoint remains the authority.
 */
@Service
public class SchoolDiscoveryService {

    private static final String GENERIC_START_MESSAGE =
            "If this email address has a School OS account, a verification code has been sent. "
                    + "The code expires in 10 minutes.";
    private static final String AUTH_ERROR = "Invalid or expired verification details.";
    private static final String RATE_ERROR = "Too many requests. Please try again later.";
    private static final String RESEND_ERROR = "Please wait before requesting another verification code.";
    private static final String AUDIT_RESOURCE = "SCHOOL_DISCOVERY";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SchoolDiscoveryChallengeRepository challenges;
    private final SchoolDiscoverySessionRepository sessions;
    private final SchoolDiscoveryHmacService hmac;
    private final SchoolDiscoveryTokenService tokens;
    private final SchoolDiscoveryMailService mail;
    private final SchoolDiscoveryEligibilityService eligibility;
    private final SchoolDiscoveryProperties properties;
    private final RateLimitBucketStore rateLimits;
    private final PlatformAuditLogService audit;
    private final TransactionTemplate adminTemplate;

    public SchoolDiscoveryService(SchoolDiscoveryChallengeRepository challenges,
                                  SchoolDiscoverySessionRepository sessions,
                                  SchoolDiscoveryHmacService hmac,
                                  SchoolDiscoveryTokenService tokens,
                                  SchoolDiscoveryMailService mail,
                                  SchoolDiscoveryEligibilityService eligibility,
                                  SchoolDiscoveryProperties properties,
                                  RateLimitBucketStore rateLimits,
                                  PlatformAuditLogService audit,
                                  @Qualifier("adminTransactionManager") PlatformTransactionManager adminTransactionManager) {
        this.challenges = challenges;
        this.sessions = sessions;
        this.hmac = hmac;
        this.tokens = tokens;
        this.mail = mail;
        this.eligibility = eligibility;
        this.properties = properties;
        this.rateLimits = rateLimits;
        this.audit = audit;
        this.adminTemplate = new TransactionTemplate(adminTransactionManager);
        this.adminTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public StartResponse start(String rawEmail, String clientIp) {
        String normalized = hmac.normalizeEmail(rawEmail);
        if (normalized.isEmpty()) return new StartResponse(GENERIC_START_MESSAGE, properties.getCodeTtlSeconds());

        enforceStartLimits(normalized, clientIp);
        Instant now = Instant.now();
        Map<String, String> allHmacs = hmac.allEmailHmacs(normalized);
        SchoolDiscoveryChallenge challenge = null;
        for (String candidate : allHmacs.values()) {
            challenge = challenges.findByEmailHmacForUpdate(candidate).orElse(null);
            if (challenge != null) break;
        }

        String code = sixDigitCode();
        String codeHmac = hmac.codeHmac(code, challenge == null ? UUID.randomUUID() : challenge.getId(), hmac.activeKeyId());
        if (challenge == null) {
            UUID id = UUID.randomUUID();
            codeHmac = hmac.codeHmac(code, id, hmac.activeKeyId());
            challenge = SchoolDiscoveryChallenge.builder()
                    .id(id)
                    .emailHmac(allHmacs.get(hmac.activeKeyId()))
                    .keyVersion(hmac.activeKeyId())
                    .codeHmac(codeHmac)
                    .attempts(0)
                    .expiresAt(now.plusSeconds(properties.getCodeTtlSeconds()))
                    .lastSentAt(now)
                    .sendsDay(LocalDate.now(ZoneOffset.UTC))
                    .sendsToday(1)
                    .createdAt(now)
                    .updatedAt(now)
                    .build();
            challenges.save(challenge);
        } else {
            if (challenge.getLastSentAt() != null
                    && now.isBefore(challenge.getLastSentAt().plusSeconds(properties.getResendCooldownSeconds()))) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, RESEND_ERROR);
            }
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            int sentToday = today.equals(challenge.getSendsDay()) ? challenge.getSendsToday() : 0;
            if (sentToday >= properties.getMaxEmailsPerDay()) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, RATE_ERROR);
            }
            sessions.revokeForChallenge(challenge.getId(), now);
            challenge.setSendsDay(today);
            challenge.setSendsToday(sentToday + 1);
            challenge.setCodeHmac(hmac.codeHmac(code, challenge.getId(), challenge.getKeyVersion()));
            challenge.setAttempts(0);
            challenge.setCodeConsumedAt(null);
            challenge.setRevokedAt(null);
            challenge.setExpiresAt(now.plusSeconds(properties.getCodeTtlSeconds()));
            challenge.setLastSentAt(now);
            challenge.setUpdatedAt(now);
            challenges.save(challenge);
        }

        audit("CODE_SENT", challenge.getEmailHmac(), clientIp, true,
                Map.of("expiresInSeconds", properties.getCodeTtlSeconds()));
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    mail.sendCode(rawEmail, code, properties.getCodeTtlSeconds() / 60);
                }
            });
        } else {
            mail.sendCode(rawEmail, code, properties.getCodeTtlSeconds() / 60);
        }
        return new StartResponse(GENERIC_START_MESSAGE, properties.getCodeTtlSeconds());
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public VerifyResponse verify(String rawEmail, String code, String clientIp) {
        String normalized = hmac.normalizeEmail(rawEmail);
        Instant now = Instant.now();
        SchoolDiscoveryChallenge challenge = null;
        for (String candidate : hmac.allEmailHmacs(normalized).values()) {
            challenge = challenges.findByEmailHmacForUpdate(candidate).orElse(null);
            if (challenge != null) break;
        }
        if (challenge == null) {
            // Best-effort timing normalisation for unknown emails.
            hmac.codeHmac(code, UUID.randomUUID(), hmac.activeKeyId());
            throw unauthorized();
        }
        if (challenge.getRevokedAt() != null || challenge.getCodeConsumedAt() != null
                || !now.isBefore(challenge.getExpiresAt())
                || challenge.getAttempts() >= properties.getMaxAttempts()) {
            throw unauthorized();
        }
        if (!hmac.codeMatches(code, challenge.getCodeHmac(), challenge.getId())) {
            int attempts = challenge.getAttempts() + 1;
            challenge.setAttempts(attempts);
            if (attempts >= properties.getMaxAttempts()) challenge.setRevokedAt(now);
            challenge.setUpdatedAt(now);
            challenges.save(challenge);
            audit("CODE_FAILED", challenge.getEmailHmac(), clientIp, false, Map.of("attempts", attempts));
            throw unauthorized();
        }

        challenge.setCodeConsumedAt(now);
        challenge.setUpdatedAt(now);
        challenges.save(challenge);
        sessions.revokeForChallenge(challenge.getId(), now);

        UUID sessionId = UUID.randomUUID();
        String rawToken = tokens.generateDiscoveryToken(sessionId, challenge.getEmailHmac());
        sessions.save(SchoolDiscoverySession.builder()
                .id(sessionId)
                .challenge(challenge)
                .emailHmac(challenge.getEmailHmac())
                .tokenHash(hmac.tokenHash(rawToken))
                .expiresAt(now.plusSeconds(properties.getCodeTtlSeconds()))
                .createdAt(now)
                .build());
        audit("TOKEN_ISSUED", challenge.getEmailHmac(), clientIp, true, Map.of());
        return new VerifyResponse(rawToken, properties.getCodeTtlSeconds());
    }

    /**
     * Consumes the discovery token in a committed admin-DB transaction BEFORE any
     * school account lookup starts in school_db. Integration tests assert this order.
     */
    public SchoolsResponse schools(String rawToken, String rawEmail, String clientIp) {
        SchoolDiscoveryTokenService.DiscoveryClaims claims;
        try {
            claims = tokens.parseDiscoveryToken(rawToken);
        } catch (Exception ex) {
            throw unauthorized();
        }
        String normalized = hmac.normalizeEmail(rawEmail);
        if (!hmac.constantTimeEquals(hmac.emailHmac(normalized, keyVersionOf(claims.emailHmac())), claims.emailHmac())) {
            throw unauthorized();
        }
        String tokenHash = hmac.tokenHash(rawToken);
        Instant now = Instant.now();
        Integer consumed = adminTemplate.execute(status ->
                sessions.consumeAtomically(claims.sessionId(), claims.emailHmac(), tokenHash, now));
        if (consumed == null || consumed != 1) throw unauthorized();

        audit("TOKEN_CONSUMED", claims.emailHmac(), clientIp, true, Map.of());
        List<EligibleSchool> schools = eligibility.findEligible(normalized);
        List<DiscoveredSchool> result = schools.stream()
                .map(school -> new DiscoveredSchool(
                        school.schoolId(), school.schoolName(), school.schoolSlug(), school.logoUrl(),
                        tokens.generateSelectionToken(claims.sessionId(), claims.emailHmac(),
                                school.schoolId(), school.schoolSlug())))
                .toList();
        audit("SCHOOLS_DISCLOSED", claims.emailHmac(), clientIp, true, Map.of("schoolCount", result.size()));
        return new SchoolsResponse(result);
    }

    public SelectResponse select(String rawSelectionToken, String rawEmail, UUID schoolId, String clientIp) {
        SchoolDiscoveryTokenService.SelectionClaims claims;
        try {
            claims = tokens.parseSelectionToken(rawSelectionToken);
        } catch (Exception ex) {
            throw unauthorized();
        }
        String normalized = hmac.normalizeEmail(rawEmail);
        if (!hmac.constantTimeEquals(hmac.emailHmac(normalized, keyVersionOf(claims.emailHmac())), claims.emailHmac())) {
            throw unauthorized();
        }
        SchoolDiscoverySession session = sessions.findById(claims.sessionId())
                .orElseThrow(SchoolDiscoveryService::unauthorized);
        Instant now = Instant.now();
        if (!hmac.constantTimeEquals(session.getEmailHmac(), claims.emailHmac())
                || session.getRevokedAt() != null || !now.isBefore(session.getExpiresAt())
                || session.getConsumedAt() == null) {
            throw unauthorized();
        }
        if (schoolId == null || !schoolId.equals(claims.schoolId())) throw unauthorized();
        if (!eligibility.isStillEligible(normalized, schoolId)) throw unauthorized();

        String schoolName = eligibility.findEligible(normalized).stream()
                .filter(s -> s.schoolId().equals(schoolId))
                .map(EligibleSchool::schoolName)
                .findFirst().orElse(null);
        audit("SCHOOL_SELECTED", claims.emailHmac(), clientIp, true, Map.of("schoolId", schoolId.toString()));
        return new SelectResponse(claims.schoolSlug(), schoolName);
    }

    private void enforceStartLimits(String normalizedEmail, String clientIp) {
        Duration window = Duration.ofSeconds(properties.getStartWindowSeconds());
        var decision = rateLimits.consume(List.of(
                new RateLimitBucketStore.Bucket("discovery:email:" + hmac.emailHmac(normalizedEmail),
                        properties.getStartLimitPerEmail(), window),
                new RateLimitBucketStore.Bucket("discovery:ip:" + hmac.ipHash(clientIp),
                        properties.getStartLimitPerIp(), window)));
        if (!decision.allowed()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, RATE_ERROR);
        }
    }

    private String keyVersionOf(String keyedValue) {
        int idx = keyedValue == null ? -1 : keyedValue.indexOf(':');
        return idx <= 0 ? hmac.activeKeyId() : keyedValue.substring(0, idx);
    }

    private static String sixDigitCode() {
        return String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, AUTH_ERROR);
    }

    private void audit(String action, String emailHmac, String clientIp, boolean success,
                       Map<String, Object> metadata) {
        String fingerprint = emailHmac == null ? "unknown" : emailHmac.substring(0, Math.min(24, emailHmac.length()));
        audit.record(null, null, null, action, AUDIT_RESOURCE, null,
                "email_hmac=" + fingerprint, hmac.ipHash(clientIp), "school-discovery", metadata, success);
    }
}
