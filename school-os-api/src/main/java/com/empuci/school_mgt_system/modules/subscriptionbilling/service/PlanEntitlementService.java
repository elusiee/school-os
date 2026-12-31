package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.common.exception.FeatureNotEntitledException;
import com.empuci.school_mgt_system.common.exception.PlanLimitExceededException;
import com.empuci.school_mgt_system.common.exception.SubscriptionInactiveException;
import com.empuci.school_mgt_system.modules.admin.entity.EntitlementOverride;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResource;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResourceAssignment;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.repository.EntitlementOverrideRepository;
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
 * Resolves and enforces the effective plan resources for an organisation.
 *
 * <p>Entitlements are data: the active subscription resolves a plan, assignments
 * on that plan supply values, and time-bounded admin overrides may adjust one
 * organisation without changing the plan. There is deliberately no fallback to
 * catalog defaults at request time — a missing assignment means the feature is
 * not included. This is the commercial source of truth and is independent of
 * RBAC permissions.</p>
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
    public static final String EXTERNAL_NOTIFICATIONS = "external_notifications";
    public static final String MASS_BILLING = "mass_billing";
    public static final String RESULT_FINALIZATION = "result_finalization";
    public static final String REPORT_EXPORT = "report_export";
    public static final String HOSTEL = "hostel";
    public static final String TRANSPORTATION = "transportation";
    public static final String RECRUITMENT = "recruitment";
    public static final String QUESTION_BANK = "question_bank";
    public static final String CURRICULUM = "curriculum";
    public static final String CBT_ASSESSMENTS = "cbt_assessments";
    public static final String STUDENT_ID_CARDS = "student_id_cards";

    private static final List<String> ENTITLED_STATUSES = List.of("ACTIVE", "TRIAL");

    private final SubscriptionRepository subscriptionRepository;
    private final PlanResourceAssignmentRepository assignmentRepository;
    private final PlanResourceRepository resourceRepository;
    private final EntitlementOverrideRepository overrideRepository;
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
        Subscription subscription = activeSubscription(organizationId);
        if (subscription == null || subscription.getPlan() == null) {
            return Map.of();
        }
        Plan plan = subscription.getPlan();
        Map<String, String> values = new LinkedHashMap<>();
        for (PlanResourceAssignment assignment : assignmentRepository
                .findByPlan_IdOrderByResource_CodeAsc(plan.getId())) {
            PlanResource resource = assignment.getResource();
            if (resource == null || !Boolean.TRUE.equals(resource.getIsActive())) {
                continue;
            }
            if (assignment.getValue() != null && !assignment.getValue().isBlank()) {
                values.put(resource.getCode().toLowerCase(Locale.ROOT), assignment.getValue());
            }
        }
        OffsetDateTime now = OffsetDateTime.now();
        for (EntitlementOverride override : overrideRepository.findActive(organizationId, now)) {
            values.put(override.getResourceCode().toLowerCase(Locale.ROOT), override.getValue());
        }
        return Map.copyOf(values);
    }

    /** True only when the organisation has a current, non-expired paid or trial subscription. */
    public boolean isSubscriptionUsable(UUID organizationId) {
        return activeSubscription(organizationId) != null;
    }

    /**
     * The subscription the backend currently treats as entitled (ACTIVE or a non-expired TRIAL).
     * Exposed so tenant-facing reads report the same lifecycle decision enforcement uses.
     */
    public Subscription currentSubscription(UUID organizationId) {
        return activeSubscription(organizationId);
    }

    /** Numeric LIMIT resource. An empty value means unlimited, but only for an entitled plan. */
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

    /** Boolean FLAG resource. Missing values are disabled — never silently enabled. */
    public boolean flag(UUID organizationId, String code) {
        String raw = value(organizationId, code);
        return raw != null && Boolean.parseBoolean(raw.trim());
    }

    /** Kept for callers that previously supplied a fallback; the fallback is intentionally ignored. */
    public boolean flag(UUID organizationId, String code, boolean ignoredFallback) {
        return flag(organizationId, code);
    }

    public void assertSubscriptionUsable(UUID organizationId) {
        if (!enforcementEnabled()) {
            return;
        }
        if (!isSubscriptionUsable(organizationId)) {
            throw new SubscriptionInactiveException(
                    "Your school does not have an active subscription. Renew or upgrade to continue.");
        }
    }

    public void assertWithinLimit(UUID organizationId, String code, long currentUsage, long requested,
                                  String displayName) {
        if (!enforcementEnabled()) {
            return;
        }
        assertSubscriptionUsable(organizationId);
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
        assertSubscriptionUsable(organizationId);
        if (!flag(organizationId, code)) {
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

    private Subscription activeSubscription(UUID organizationId) {
        Subscription subscription = subscriptionRepository
                .findFirstByOrganizationIdAndStatusInOrderByCreatedAtDesc(organizationId, ENTITLED_STATUSES)
                .orElse(null);
        if (subscription == null) {
            return null;
        }
        OffsetDateTime now = OffsetDateTime.now();
        if (subscription.getEndDate() != null && subscription.getEndDate().isBefore(now)) {
            return null;
        }
        if ("TRIAL".equalsIgnoreCase(subscription.getStatus())
                && subscription.getTrialEndsAt() != null
                && subscription.getTrialEndsAt().isBefore(now)) {
            return null;
        }
        return subscription;
    }

    private String value(UUID organizationId, String code) {
        if (organizationId == null || code == null) {
            return null;
        }
        PlanEntitlementService cached = self != null ? self : this;
        return cached.entitlements(organizationId).get(code.toLowerCase(Locale.ROOT));
    }
}
