package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.common.exception.FeatureNotEntitledException;
import com.empuci.school_mgt_system.common.exception.PlanLimitExceededException;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResource;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResourceAssignment;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceAssignmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.config.SubscriptionBillingProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Resolves the effective plan resources for an organization.
 *
 * <p>Resources are data, not columns: a plan's assignment overrides the catalog
 * default. Adding or removing a restriction is an admin API call, not a schema
 * or code change. Tenant requests read the admin DB through a short-lived cache,
 * mirroring the existing FeatureFlagReader pattern.</p>
 */
@Service
@RequiredArgsConstructor
public class PlanEntitlementService {

    public static final String MAX_USERS = "max_users";
    public static final String MAX_STUDENTS = "max_students";
    public static final String MAX_BRANCHES = "max_branches";
    public static final String STORAGE_LIMIT_MB = "storage_limit_mb";
    public static final String REPORT_CARD_GENERATION = "report_card_generation";
    public static final String REPORT_GENERATION = "report_generation";
    public static final String STUDENT_BULK_IMPORT = "student_bulk_import";
    public static final String ASSET_UPLOAD = "asset_upload";

    private final SubscriptionRepository subscriptionRepository;
    private final PlanResourceAssignmentRepository assignmentRepository;
    private final PlanResourceRepository resourceRepository;
    private final SubscriptionBillingProperties properties;

    // Call the cached method through the proxy; direct self-invocation would bypass the cache.
    @Autowired
    @Lazy
    private PlanEntitlementService self;

    @Cacheable(value = "planEntitlements", key = "#organizationId", unless = "#result == null")
    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public Map<String, String> entitlements(UUID organizationId) {
        if (organizationId == null) {
            return Map.of();
        }
        Subscription subscription = subscriptionRepository
                .findFirstByOrganizationIdAndStatusOrderByCreatedAtDesc(organizationId, "ACTIVE")
                .orElse(null);
        if (subscription == null || subscription.getEndDate() != null
                && subscription.getEndDate().isBefore(OffsetDateTime.now())) {
            return Map.of();
        }
        Plan plan = subscription.getPlan();
        if (plan == null) {
            return Map.of();
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (PlanResourceAssignment assignment : assignmentRepository
                .findByPlan_IdOrderByResource_CodeAsc(plan.getId())) {
            PlanResource resource = assignment.getResource();
            if (resource != null && resource.getIsActive() != null && resource.getIsActive()) {
                values.put(resource.getCode(), assignment.getValue());
            }
        }
        return Map.copyOf(values);
    }

    /** Numeric LIMIT resource. Empty means unlimited. */
    public Optional<Long> limit(UUID organizationId, String code) {
        String raw = value(organizationId, code);
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            long parsed = Long.parseLong(raw.trim());
            return parsed < 0 ? Optional.empty() : Optional.of(parsed);
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    /** Boolean FLAG resource. Falls back to the catalog default, then the supplied default. */
    public boolean flag(UUID organizationId, String code, boolean fallback) {
        String raw = value(organizationId, code);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        return Boolean.parseBoolean(raw.trim());
    }

    public void assertWithinLimit(UUID organizationId, String code, long currentUsage, long requested,
                                  String displayName) {
        if (!enforcementEnabled()) {
            return;
        }
        Optional<Long> limit = limit(organizationId, code);
        if (limit.isEmpty()) {
            return;
        }
        if (currentUsage + requested > limit.get()) {
            throw new PlanLimitExceededException(code,
                    "Your plan allows " + limit.get() + " " + displayName
                            + ". Upgrade your plan or remove existing records to continue.");
        }
    }

    public void assertFeatureAllowed(UUID organizationId, String code, String displayName) {
        if (!enforcementEnabled()) {
            return;
        }
        if (!flag(organizationId, code, true)) {
            throw new FeatureNotEntitledException(code,
                    "Your plan does not include " + displayName + ". Upgrade your plan to continue.");
        }
    }

    public boolean enforcementEnabled() {
        return properties == null || properties.enforcePlanResources();
    }

    @CacheEvict(value = "planEntitlements", key = "#organizationId")
    public void evict(UUID organizationId) {
        // cache eviction only
    }

    /** Evicts every cached entry; used when a plan definition itself changes. */
    @CacheEvict(value = "planEntitlements", allEntries = true)
    public void evictAll() {
        // cache eviction only
    }

    private String value(UUID organizationId, String code) {
        String normalized = code.toLowerCase(Locale.ROOT);
        PlanEntitlementService cached = self != null ? self : this;
        String assigned = cached.entitlements(organizationId).get(normalized);
        if (assigned != null) {
            return assigned;
        }
        return resourceRepository.findByCode(normalized)
                .map(PlanResource::getDefaultValue)
                .orElse(null);
    }
}
