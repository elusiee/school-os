package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.config.RecaptchaConfigService;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformSetting;
import com.empuci.school_mgt_system.security.SecretCipher;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecaptchaAdminService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager em;

    private final SecretCipher cipher;
    private final RecaptchaConfigService configService;

    public record UpdateRequest(String siteKey, String secretKey, Double minScore) {}

    @Transactional(transactionManager = "adminTransactionManager")
    public void update(UpdateRequest req, UUID adminId) {

        // 1. Validate new secret by calling Google's siteverify with a dummy token.
        //    A valid secret returns {success:false, "error-codes":["invalid-input-response"]}.
        //    An invalid secret returns {success:false, "error-codes":["invalid-input-secret"]}.
        if (req.secretKey() != null && !req.secretKey().isBlank()) {
            assertSecretIsValid(req.secretKey());
        }

        // 2. Persist
        if (req.siteKey() != null) upsert("recaptcha.site_key", req.siteKey(), false, adminId);
        if (req.secretKey() != null && !req.secretKey().isBlank())
            upsert("recaptcha.secret_key", cipher.encrypt(req.secretKey()), true, adminId);
        if (req.minScore() != null) upsert("recaptcha.min_score", req.minScore().toString(), false, adminId);

        // 3. Instant propagation
        configService.evictConfig();
        // featureFlagReader.evict(...) not needed here — flag unchanged
    }

    private void assertSecretIsValid(String secret) {
        try {
            var body = "secret=" + URLEncoder.encode(secret, StandardCharsets.UTF_8)
                    + "&response=dummy-token-for-validation";
            var resp = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder()
                            .uri(URI.create("https://www.google.com/recaptcha/api/siteverify"))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .timeout(Duration.ofSeconds(5))
                            .POST(HttpRequest.BodyPublishers.ofString(body))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());

            // crude but effective: invalid secret produces a specific error code
            if (resp.body().contains("invalid-input-secret")) {
                throw new IllegalArgumentException("New secret key is not valid");
            }
            // success:false + invalid-input-response == correct secret, dummy token rejected. ✅
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Could not verify secret with Google", e);
        }
    }

    private void upsert(String key, String value, boolean sensitive, UUID adminId) {
        // Find admin
        PlatformAdmin admin = em.find(PlatformAdmin.class, adminId);
        var existing = em.createQuery(
                        "SELECT s FROM PlatformSetting s WHERE s.settingKey = :k", PlatformSetting.class)
                .setParameter("k", key)
                .getResultList();

        if (existing.isEmpty()) {
            em.persist(PlatformSetting.builder()
                    .settingKey(key).settingValue(value)
                    .isSensitive(sensitive).updatedBy(admin).build());
        } else {
            var s = existing.getFirst();
            s.setSettingValue(value);
            s.setIsSensitive(sensitive);
            s.setUpdatedBy(admin);
            s.setUpdatedAt(OffsetDateTime.now());
            em.merge(s);
        }
    }
}