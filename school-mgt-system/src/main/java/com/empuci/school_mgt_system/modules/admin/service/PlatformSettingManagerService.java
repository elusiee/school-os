package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.shared.FeatureFlagReader;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformSettingUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSettingResponse;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformSetting;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionBillingSettingsService;

import com.empuci.school_mgt_system.security.SecretCipher;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PlatformSettingManagerService {

    public static final String KEY_RECAPTCHA_SITE_KEY   = "RECAPTCHA.SITE_KEY";
    public static final String KEY_RECAPTCHA_SECRET_KEY = "RECAPTCHA.SECRET_KEY";
    public static final String KEY_RECAPTCHA_MIN_SCORE  = "RECAPTCHA.MIN_SCORE";
    private static final String RECAPTCHA_PREFIX        = "RECAPTCHA.";
    /** Sent by the API for masked secrets; never store this as a real value. */
    private static final String MASKED_VALUE            = "********";

    @Value("${google.recaptcha.verify.url}")
    private String verifyUrl;

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;

    private final SecretCipher cipher;
    private final FeatureFlagReader featureFlagReader;
    private final SubscriptionBillingSettingsService subscriptionBillingSettings;

    // ============================================================
    // EXISTING GENERIC SETTING METHODS
    // ============================================================

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformSettingResponse> getAllSettings() {
        List<PlatformSetting> settings = adminEntityManager.createQuery(
                        "SELECT s FROM PlatformSetting s LEFT JOIN FETCH s.updatedBy ORDER BY s.settingKey ASC", PlatformSetting.class)
                .getResultList();

        List<PlatformSettingResponse> responses = new ArrayList<>();
        for (PlatformSetting setting : settings) {
            responses.add(mapToResponse(setting));
        }
        return responses;
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformSettingResponse getSettingByKey(String key) {
        // normalise — everything is stored uppercase
        PlatformSetting setting = adminEntityManager.find(PlatformSetting.class, key.trim().toUpperCase());
        if (setting == null) {
            throw new ResourceNotFoundException(
                    "Platform configuration setting variable not found for key: " + key);
        }
        return mapToResponse(setting);
    }

    /**
     * Upsert a platform setting. Sensitive values are AES-GCM encrypted at rest.
     * Evicts the recaptcha config cache when any RECAPTCHA.* key changes so
     * toggling the secret does not lag behind by the cache TTL.
     */
    @CacheEvict(
            value = "recaptchaConfig",
            allEntries = true,
            condition = "#p0.settingKey() != null && #p0.settingKey().trim().toUpperCase().startsWith('RECAPTCHA.')"
    )
    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformSettingResponse upsertSetting(PlatformSettingUpsertRequest request, UUID adminId) {
        String key = request.settingKey().trim().toUpperCase();
        PlatformSetting existing = adminEntityManager.find(PlatformSetting.class, key);
        boolean keepExistingSecret = existing != null
                && Boolean.TRUE.equals(existing.getIsSensitive())
                && (request.settingValue() == null
                    || request.settingValue().isBlank()
                    || MASKED_VALUE.equals(request.settingValue()));
        String suppliedValue = keepExistingSecret
                ? readRawSetting(key)
                : request.settingValue();
        boolean sensitive = keepExistingSecret
                ? Boolean.TRUE.equals(existing.getIsSensitive())
                : request.isSensitive();

        upsertSettingInternal(key, suppliedValue, sensitive, adminId, request.description());
        if (key.startsWith("SUBSCRIPTION.")) {
            subscriptionBillingSettings.evict();
        }

        PlatformSetting saved = adminEntityManager.find(PlatformSetting.class, key);
        return mapToResponse(saved);
    }

    // ============================================================
    // RECAPTCHA CONFIG — cached read
    // ============================================================

    public record RecaptchaConfig(boolean enabled, String siteKey, String secretKey, double minScore) {}

    public record RecaptchaUpdateRequest(
            @jakarta.validation.constraints.Size(max = 512) String siteKey,
            @jakarta.validation.constraints.Size(max = 512) String secretKey,
            @jakarta.validation.constraints.DecimalMin("0.0") @jakarta.validation.constraints.DecimalMax("1.0") Double minScore) {}

    /**
     * Single source of truth for reCAPTCHA at runtime.
     * MUST be called from OUTSIDE this class (e.g. from a controller or
     * another service) for @Cacheable to work — self-invocation bypasses AOP.
     */
    @Cacheable(value = "recaptchaConfig", key = "'cfg'")
    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public RecaptchaConfig loadRecaptchaConfig() {
        boolean enabled  = featureFlagReader.isEnabled(FeatureFlagReader.RECAPTCHA_ENABLED);
        String  siteKey  = readRawSetting(KEY_RECAPTCHA_SITE_KEY);
        String  secret   = readRawSetting(KEY_RECAPTCHA_SECRET_KEY);
        double  minScore = parseDouble(readRawSetting(KEY_RECAPTCHA_MIN_SCORE), 0.5);

        return new RecaptchaConfig(enabled, siteKey, secret, minScore);
    }

    /** Manual cache reset — callable from a "refresh config" admin action. */
    @CacheEvict(value = "recaptchaConfig", allEntries = true)
    public void evictRecaptchaConfigCache() { }

    // ============================================================
    // RECAPTCHA CONFIG — admin update (validate → encrypt → persist → evict)
    // ============================================================

    @CacheEvict(value = "recaptchaConfig", allEntries = true)
    @Transactional(transactionManager = "adminTransactionManager")
    public void updateRecaptchaConfig(RecaptchaUpdateRequest req, UUID adminId) {

        // 1. Validate against Google BEFORE persisting.
        //    A valid secret returns {"success":false,"error-codes":["invalid-input-response"]}
        //    An invalid secret returns {"success":false,"error-codes":["invalid-input-secret"]}
        if (req.secretKey() != null && !req.secretKey().isBlank()) {
            verifySecretWithGoogle(req.secretKey());
        }

        // 2. Persist. Only sensitive fields (secret) get encrypted.
        if (req.siteKey() != null) {
            upsertSettingInternal(
                    KEY_RECAPTCHA_SITE_KEY, req.siteKey(), false, adminId,
                    "Google reCAPTCHA public site key");
        }
        if (req.secretKey() != null && !req.secretKey().isBlank()) {
            upsertSettingInternal(
                    KEY_RECAPTCHA_SECRET_KEY, req.secretKey(), true, adminId,
                    "Google reCAPTCHA secret key (encrypted at rest)");
        }
        if (req.minScore() != null) {
            upsertSettingInternal(
                    KEY_RECAPTCHA_MIN_SCORE, req.minScore().toString(), false, adminId,
                    "Google reCAPTCHA v3 minimum score threshold (0.0–1.0)");
        }
        // @CacheEvict on the method handles cache invalidation.
    }

    // ============================================================
    // INTERNAL HELPERS
    // ============================================================

    /**
     * Reads a setting bypassing the API mask and decrypting sensitive values.
     * Only for internal use — never return this raw value to a client.
     */
    private String readRawSetting(String key) {
        PlatformSetting setting = adminEntityManager.find(PlatformSetting.class, key);
        if (setting == null || setting.getSettingValue() == null) return null;

        String value = setting.getSettingValue();
        return Boolean.TRUE.equals(setting.getIsSensitive()) ? cipher.decrypt(value) : value;
    }

    /**
     * Shared upsert used by both the generic endpoint and the recaptcha-specific
     * update. Encrypts the value if sensitive. Does NOT trigger cache eviction —
     * that is the caller's responsibility via @CacheEvict.
     */
    private void upsertSettingInternal(String key,
                                       String rawValue,
                                       boolean sensitive,
                                       UUID adminId,
                                       String description) {
        PlatformAdmin currentAdmin = adminId != null
                ? adminEntityManager.find(PlatformAdmin.class, adminId)
                : null;

        PlatformSetting existing = adminEntityManager.find(PlatformSetting.class, key);
        String storedValue = sensitive && rawValue != null ? cipher.encrypt(rawValue) : rawValue;
        OffsetDateTime now = OffsetDateTime.now();

        if (existing == null) {
            existing = PlatformSetting.builder()
                    .settingKey(key)
                    .settingValue(storedValue)
                    .description(description)
                    .isSensitive(sensitive)
                    .updatedBy(currentAdmin)
                    .build();
            adminEntityManager.persist(existing);
        } else {
            existing.setSettingValue(storedValue);
            existing.setDescription(description);
            existing.setIsSensitive(sensitive);
            existing.setUpdatedBy(currentAdmin);
            existing.setUpdatedAt(now);
            adminEntityManager.merge(existing);
        }
    }

    /**
     * Sends a dummy token to Google's siteverify endpoint. The response's
     * error code distinguishes "wrong secret" from "token rejected (correct
     * secret)". Cheap validation (~100 ms) done once at save time.
     */
    private void verifySecretWithGoogle(String secret) {
        try {
            String body = "secret=" + URLEncoder.encode(secret, StandardCharsets.UTF_8)
                    + "&response=dummy-token-for-validation";

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

            HttpRequest httpReq = HttpRequest.newBuilder()
                    .uri(URI.create(verifyUrl))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .timeout(Duration.ofSeconds(5))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> resp = client.send(httpReq, HttpResponse.BodyHandlers.ofString());

            if (resp.body().contains("invalid-input-secret")) {
                throw new IllegalArgumentException("New reCAPTCHA secret is not valid");
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Could not verify secret with Google", e);
        }
    }

    private double parseDouble(String s, double def) {
        try { return s == null ? def : Double.parseDouble(s); }
        catch (NumberFormatException e) { return def; }
    }

    private PlatformSettingResponse mapToResponse(PlatformSetting setting) {
        // Values are masked in the response regardless of encryption.
        String evaluatedValue = Boolean.TRUE.equals(setting.getIsSensitive()) && setting.getSettingValue() != null
                ? "********"
                : setting.getSettingValue();

        return new PlatformSettingResponse(
                setting.getSettingKey(),
                evaluatedValue,
                setting.getDescription(),
                setting.getIsSensitive(),
                setting.getUpdatedBy() != null ? setting.getUpdatedBy().getId() : null,
                setting.getUpdatedBy() != null ? setting.getUpdatedBy().getEmail() : "SYSTEM",
                setting.getCreatedAt(),
                setting.getUpdatedAt()
        );
    }
}