package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.SubscriptionCheckoutRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.SubscriptionCheckoutResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.repository.PaymentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.dto.TenantCheckoutRequest;
import com.empuci.school_mgt_system.modules.subscriptionbilling.dto.TenantPaymentResponse;
import com.empuci.school_mgt_system.modules.subscriptionbilling.dto.TenantPlanResourceResponse;
import com.empuci.school_mgt_system.modules.subscriptionbilling.dto.TenantPlanResponse;
import com.empuci.school_mgt_system.modules.subscriptionbilling.dto.TenantSubscriptionResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Tenant-facing reads and self-serve checkout. Every method takes the organization
 * id from the authenticated session; the school slug in the URL is never trusted.
 */
@Service
@RequiredArgsConstructor
public class TenantSubscriptionService {

    private final PlanRepository planRepository;
    private final PaymentRepository paymentRepository;
    private final PlanResourceRepository resourceRepository;
    private final PlanEntitlementService entitlementService;
    private final SubscriptionCheckoutService checkoutService;
    private final SubscriptionPaymentProviderRegistry providerRegistry;
    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final BranchRepository branchRepository;
    private final AssetRepository assetRepository;
    private final com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository organizationRepository;
    private final com.empuci.school_mgt_system.common.portal.PortalUrlBuilder portalUrlBuilder;
    private final SubscriptionBillingSettingsService settings;

    /**
     * Reads the same subscription the entitlement checks use, so a valid TRIAL is visible
     * while EXPIRED, SUSPENDED and lapsed trials stay out of the "current" view.
     */
    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public Optional<TenantSubscriptionResponse> current(UUID organizationId) {
        return Optional.ofNullable(entitlementService.currentSubscription(organizationId))
                .map(this::toResponse);
    }

    public List<TenantPlanResponse> plans() {
        return planRepository.findByIsActiveTrueAndIsPublicTrue().stream().map(this::toResponse).toList();
    }

    public SubscriptionCheckoutResponse checkout(UUID organizationId, TenantCheckoutRequest request) {
        String slug = organizationRepository.findById(organizationId)
                .map(com.empuci.school_mgt_system.modules.organization.entity.Organization::getSlug)
                .orElse(null);
        String base = settings.returnUrl();
        String callbackUrl = base == null || base.isBlank()
                ? portalUrlBuilder.buildSchoolUrl(slug, "/subscription/callback")
                : base.replaceAll("/+$", "") + "/" + (slug == null ? "" : slug) + "/subscription/callback";
        return checkoutService.checkout(new SubscriptionCheckoutRequest(
                organizationId,
                request.planId(),
                request.durationMonths(),
                request.providerCode(),
                request.billingEmail()
        ), null, callbackUrl);
    }

    public List<TenantPlanResourceResponse> resources(UUID organizationId) {
        return resourceRepository.findByIsActiveTrueOrderByCodeAsc().stream()
                .map(resource -> {
                    String code = resource.getCode();
                    Optional<Long> limit = entitlementService.limit(organizationId, code);
                    long used = usage(organizationId, code);
                    boolean allowed = "FLAG".equalsIgnoreCase(resource.getType())
                            ? entitlementService.flag(organizationId, code)
                            : limit.isEmpty() || used < limit.get();
                    Long remaining = limit.map(value -> Math.max(0, value - used)).orElse(null);
                    return new TenantPlanResourceResponse(
                            code, resource.getName(), resource.getType(), limit.orElse(null),
                            used, remaining, allowed);
                })
                .toList();
    }

    public List<TenantPaymentResponse> payments(UUID organizationId) {
        return paymentRepository.findByOrganizationId(organizationId).stream()
                .map(this::toPaymentResponse)
                .toList();
    }

    public Map<String, String> providers() {
        return providerRegistry.availableProviders();
    }

    private long usage(UUID organizationId, String code) {
        return switch (code) {
            case PlanEntitlementService.MAX_USERS -> userRepository.countActiveStaffByOrganizationId(organizationId);
            case PlanEntitlementService.MAX_STUDENTS -> studentProfileRepository
                    .countByOrganizationIdAndEnrollmentStatus(organizationId,
                            com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus.ACTIVE);
            case PlanEntitlementService.MAX_BRANCHES -> branchRepository.findByOrganizationId(organizationId).size();
            case PlanEntitlementService.STORAGE_LIMIT_MB -> assetRepository.totalBytesForOrganization(organizationId) / (1024L * 1024L);
            default -> 0L;
        };
    }

    private TenantSubscriptionResponse toResponse(Subscription subscription) {
        Plan plan = subscription.getPlan();
        // The entitlement service only returns a subscription that is currently usable.
        // The status is passed through unchanged: a TRIAL is never relabelled as ACTIVE.
        return new TenantSubscriptionResponse(
                subscription.getId(),
                subscription.getStatus(),
                plan == null ? null : plan.getId(),
                plan == null ? null : plan.getName(),
                plan == null ? null : plan.getCode(),
                subscription.getStartDate(),
                subscription.getEndDate(),
                true,
                subscription.getTrialStartedAt(),
                subscription.getTrialEndsAt()
        );
    }

    private TenantPlanResponse toResponse(Plan plan) {
        return new TenantPlanResponse(
                plan.getId(), plan.getName(), plan.getCode(), plan.getDescription(),
                plan.getPrice(), plan.getCurrency(), plan.getBillingInterval());
    }

    private TenantPaymentResponse toPaymentResponse(Payment payment) {
        Map<String, Object> metadata = payment.getMetadata() == null ? Map.of() : payment.getMetadata();
        Object checkoutUrl = metadata.get("checkoutUrl");
        return new TenantPaymentResponse(
                payment.getId(), payment.getProviderReference(), payment.getProvider(), payment.getStatus(),
                payment.getAmount(), payment.getCurrency(),
                checkoutUrl == null ? null : checkoutUrl.toString(),
                payment.getCreatedAt(), payment.getPaidAt());
    }
}
