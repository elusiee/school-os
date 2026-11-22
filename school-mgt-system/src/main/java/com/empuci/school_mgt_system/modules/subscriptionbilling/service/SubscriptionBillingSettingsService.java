package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformSetting;
import com.empuci.school_mgt_system.modules.subscriptionbilling.config.SubscriptionBillingProperties;
import com.empuci.school_mgt_system.security.SecretCipher;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runtime configuration for subscription payments.
 *
 * <p>Platform properties are the primary source; environment variables remain the
 * bootstrap fallback. Sensitive values are decrypted on read and are never exposed
 * by this service to a controller.</p>
 */
@Service
@RequiredArgsConstructor
public class SubscriptionBillingSettingsService {

    public static final String KEY_PROVIDER = "SUBSCRIPTION.PAYMENT_PROVIDER";
    public static final String KEY_PAYSTACK_SECRET = "SUBSCRIPTION.PAYSTACK.SECRET_KEY";
    public static final String KEY_PAYSTACK_WEBHOOK_SECRET = "SUBSCRIPTION.PAYSTACK.WEBHOOK_SECRET";
    public static final String KEY_CALLBACK_URL = "SUBSCRIPTION.PAYMENT.CALLBACK_URL";
    public static final String KEY_RETURN_URL = "SUBSCRIPTION.PAYMENT.RETURN_URL";
    public static final String KEY_PAYSTACK_INITIALIZE_URL = "SUBSCRIPTION.PAYSTACK.INITIALIZE_URL";
    public static final String KEY_PAYSTACK_VERIFY_URL = "SUBSCRIPTION.PAYSTACK.VERIFY_URL";

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;

    private final SecretCipher cipher;
    private final SubscriptionBillingProperties properties;

    // Call the cached reader through the proxy so local lookups honour the cache.
    @Autowired
    @Lazy
    private SubscriptionBillingSettingsService self;

    @Cacheable(value = "subscriptionBillingSettings", key = "#key")
    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public String raw(String key) {
        PlatformSetting setting = adminEntityManager.find(PlatformSetting.class, key);
        if (setting == null || setting.getSettingValue() == null || setting.getSettingValue().isBlank()) {
            return null;
        }
        return Boolean.TRUE.equals(setting.getIsSensitive())
                ? cipher.decrypt(setting.getSettingValue())
                : setting.getSettingValue();
    }

    public String defaultProvider() {
        return value(KEY_PROVIDER, properties.defaultProvider());
    }

    public String currency() {
        return properties.currency();
    }

    public String paystackSecretKey() {
        return value(KEY_PAYSTACK_SECRET, properties.paystackSecretKey());
    }

    public String paystackWebhookSecret() {
        return value(KEY_PAYSTACK_WEBHOOK_SECRET, properties.paystackWebhookSecret());
    }

    public String callbackUrl() {
        return value(KEY_CALLBACK_URL, properties.callbackUrl());
    }

    public String returnUrl() {
        return value(KEY_RETURN_URL, properties.returnUrl());
    }

    public String paystackInitializeUrl() {
        return value(KEY_PAYSTACK_INITIALIZE_URL, properties.paystackInitializeUrl());
    }

    public String paystackVerifyUrl() {
        return value(KEY_PAYSTACK_VERIFY_URL, properties.paystackVerifyUrl());
    }

    @CacheEvict(value = "subscriptionBillingSettings", allEntries = true)
    public void evict() {
        // cache eviction only
    }

    private String value(String key, String fallback) {
        String stored = self.raw(key);
        return stored == null || stored.isBlank() ? fallback : stored;
    }
}
