package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.common.shared.FeatureFlagReader;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformFeatureFlagRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformFeatureFlagResponse;
import com.empuci.school_mgt_system.modules.admin.entity.FeatureFlag;
import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.crossstore.ChangeSetPersister;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlatformFeatureFlagService {

    @PersistenceContext(unitName = "adminEntityManagerFactory")
    private final EntityManager adminEntityManager;
    private final FeatureFlagReader featureFlagReader;
    private final PlatformSettingManagerService platformSettingManagerService;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PlatformFeatureFlagResponse> getAllFeatureFlags() {
        List<FeatureFlag> flags = adminEntityManager.createQuery(
                        "SELECT f FROM FeatureFlag f ORDER BY f.featureKey ASC", FeatureFlag.class)
                .getResultList();

        List<PlatformFeatureFlagResponse> responseList = new ArrayList<>();
        for (FeatureFlag flag : flags) {
            responseList.add(mapToResponse(flag));
        }
        return responseList;
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformFeatureFlagResponse getFeatureFlagByKey(String featureKey) {
        try {
            FeatureFlag flag = adminEntityManager.createQuery(
                            "SELECT f FROM FeatureFlag f WHERE f.featureKey = :featureKey", FeatureFlag.class)
                    .setParameter("featureKey", featureKey)
                    .getSingleResult();
            return mapToResponse(flag);
        } catch (NoResultException e) {
            throw new NoResultException("Feature flag not found: " + featureKey);   // maps to 404
        }
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformFeatureFlagResponse createFeatureFlag(PlatformFeatureFlagRequest request) {
        FeatureFlag flag = FeatureFlag.builder()
                .featureKey(request.featureKey().toUpperCase().trim())
                .description(request.description())
                .enabled(request.enabled())
                .rolloutPercentage(request.rolloutPercentage())
                .build();

        adminEntityManager.persist(flag);
        return mapToResponse(flag);
    }

    @CacheEvict(
            value = "recaptchaConfig",
            allEntries = true,
            condition = "'RECAPTCHA_ENABLED'.equals(#featureKey.toUpperCase())"
    )
    @Transactional(transactionManager = "adminTransactionManager")
    public PlatformFeatureFlagResponse updateFeatureFlag(String featureKey, PlatformFeatureFlagRequest request) {
        try {
            FeatureFlag flag = adminEntityManager.createQuery(
                            "SELECT f FROM FeatureFlag f WHERE f.featureKey = :featureKey", FeatureFlag.class)
                    .setParameter("featureKey", featureKey)
                    .getSingleResult();

            flag.setDescription(request.description());
            flag.setEnabled(request.enabled());
            flag.setRolloutPercentage(request.rolloutPercentage());
            flag.setUpdatedAt(OffsetDateTime.now());

            FeatureFlag updated = adminEntityManager.merge(flag);
            featureFlagReader.evict(updated.getFeatureKey());
            if ("RECAPTCHA_ENABLED".equals(updated.getFeatureKey())) {
                platformSettingManagerService.evictRecaptchaConfigCache();     // 👈 keeps them in sync
            }
            return mapToResponse(updated);
        } catch (NoResultException e) {
            throw new NoResultException("Feature flag not found: " + featureKey);   // maps to 404
        }
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void deleteFeatureFlag(String featureKey) {
        try {
            FeatureFlag flag = adminEntityManager.createQuery(
                            "SELECT f FROM FeatureFlag f WHERE f.featureKey = :featureKey", FeatureFlag.class)
                    .setParameter("featureKey", featureKey)
                    .getSingleResult();
            adminEntityManager.remove(flag);
        } catch (NoResultException e) {
            throw new NoResultException("Feature flag not found: " + featureKey);
        }
    }

    // Fixed: Added the missing conversion method to instantiate your modern immutable Record response DTO
    private PlatformFeatureFlagResponse mapToResponse(FeatureFlag flag) {
        return new PlatformFeatureFlagResponse(
                flag.getId(),
                flag.getFeatureKey(),
                flag.getDescription(),
                flag.getEnabled(),
                flag.getRolloutPercentage(),
                flag.getCreatedAt(),
                flag.getUpdatedAt()
        );
    }
}
