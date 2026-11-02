package com.empuci.school_mgt_system.config;

import com.empuci.school_mgt_system.common.shared.FeatureFlagReader;
import com.empuci.school_mgt_system.security.SecretCipher;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

@Slf4j
@Service
public class RecaptchaConfigService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private EntityManager em;

    private final FeatureFlagReader featureFlagReader;
    private final SecretCipher cipher;

    public RecaptchaConfigService(FeatureFlagReader featureFlagReader, SecretCipher cipher) {
        this.featureFlagReader = featureFlagReader;
        this.cipher = cipher;
    }

    public record RecaptchaConfig(boolean enabled, String siteKey, String secretKey, double minScore) {}

    @Cacheable(value = "recaptchaConfig", key = "'cfg'")
    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public RecaptchaConfig load() {
        boolean enabled = featureFlagReader.isEnabled(FeatureFlagReader.RECAPTCHA_ENABLED);
        String siteKey = readSetting("RECAPTCHA.SITE_KEY");

        // Safely catch decryption errors if a token isn't encrypted yet in local dev environments
        String rawSecret = readSetting("RECAPTCHA.SECRET_KEY");
        String secret = null;
        if (rawSecret != null) {
            try {
                secret = cipher.decrypt(rawSecret);
            } catch (Exception e) {
                log.warn("Failed to decrypt reCAPTCHA secret key, treating as plain-text raw key placeholder", e);
                secret = rawSecret;
            }
        }

        double minScore = parseDouble(readSetting("RECAPTCHA.MIN_SCORE"), 0.5);
        return new RecaptchaConfig(enabled, siteKey, secret, minScore);
    }

    @CacheEvict(value = "recaptchaConfig", allEntries = true)
    public void evictConfig() { }

    /** Public-facing view — never exposes the secret. */
    public PublicView publicView() {
        RecaptchaConfig c = load();
        return new PublicView(c.enabled(),
                c.enabled() ? c.siteKey() : null);
    }

    public record PublicView(boolean recaptchaEnabled, String recaptchaSiteKey) {}

    // --- helpers ---------------------------------------------------------
    private String readSetting(String key) {
        if (key == null) return null;

        // 💡 THE FIX: Forces lookups against your fully upper-cased database properties map
        String upperKey = key.toUpperCase(Locale.ROOT).trim();

        var q = em.createQuery(
                "SELECT s.settingValue FROM PlatformSetting s WHERE s.settingKey = :k", String.class);
        q.setParameter("k", upperKey);
        var res = q.getResultList();
        return res.isEmpty() ? null : res.get(0);
    }

    private double parseDouble(String s, double def) {
        try { return s == null ? def : Double.parseDouble(s); }
        catch (NumberFormatException e) { return def; }
    }
}
