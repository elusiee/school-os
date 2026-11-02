package com.empuci.school_mgt_system.common.shared;

import com.empuci.school_mgt_system.modules.admin.entity.FeatureFlag;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class FeatureFlagReader {

    public static final String RECAPTCHA_ENABLED = "RECAPTCHA_ENABLED";

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private EntityManager adminEntityManager;

    /**
     * Reads a flag from the admin DB. Cached for 30s to avoid hitting the
     * admin DB on every tenant request. Fail-safe: returns false on any error,
     * so a broken admin DB cannot accidentally disable security features
     * or, worse, silently enable them.
     */

    @Cacheable(value = "featureFlags", key = "#p0", unless = "#result == null")
    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public boolean isEnabled(String featureKey) {
        try {
            FeatureFlag flag = adminEntityManager.createQuery(
                            "SELECT f FROM FeatureFlag f WHERE f.featureKey = :k", FeatureFlag.class)
                    .setParameter("k", featureKey)
                    .getSingleResult();
            return Boolean.TRUE.equals(flag.getEnabled());
        } catch (NoResultException e) {
            // Unknown flag → treat as disabled (fail-safe default)
            return false;
        } catch (Exception e) {
            log.error("Failed to read feature flag {}", featureKey, e);
            return false;
        }
    }

    /** Call this after an admin update so the change is instant, not 30s delayed. */
    @CacheEvict(value = "featureFlags", key = "#featureKey")
    public void evict(String featureKey) { }
}