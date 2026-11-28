package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.SubscriptionCheckoutRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.SubscriptionCheckoutResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionCheckoutService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionPaymentProviderRegistry;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/** Admin-triggered subscription checkout. Provider selection is data, not code. */
@RestController
@RequestMapping("/subscription-checkout")
@RequiredArgsConstructor
public class PlatformSubscriptionCheckoutController {

    private final SubscriptionCheckoutService checkoutService;
    private final SubscriptionPaymentProviderRegistry providerRegistry;
    private final PlatformAuditLogService auditLogService;
    private final com.empuci.school_mgt_system.common.portal.PortalUrlBuilder portalUrlBuilder;
    private final com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionBillingSettingsService settings;

    @PostMapping
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<SubscriptionCheckoutResponse> checkout(
            @Valid @RequestBody SubscriptionCheckoutRequest request,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        UUID adminId = principal == null ? null : principal.adminId();
        // The success audit is written inside SubscriptionCheckoutService's transaction.
        // Only failure auditing stays here, using REQUIRES_NEW so it survives rollback.
        try {
            String callbackUrl = settings.callbackUrl();
            if (callbackUrl == null || callbackUrl.isBlank()) {
                callbackUrl = portalUrlBuilder.buildAdminUrl("/billing/callback");
            }
            SubscriptionCheckoutResponse result = checkoutService.checkout(request, adminId, callbackUrl);
            return ResponseEntity.status(HttpStatus.CREATED).body(result);
        } catch (RuntimeException ex) {
            recordFailureAudit(adminId, request, ex);
            throw ex;
        }
    }

    private void recordFailureAudit(UUID adminId, SubscriptionCheckoutRequest request, RuntimeException original) {
        try {
            // Never persist raw provider/error messages: they can contain credentials,
            // tokens or personal data. A stable class name is sufficient for investigation.
            auditLogService.record(adminId, request.organizationId(), null, "SUBSCRIPTION_CHECKOUT_STARTED",
                    "PAYMENT", null, "Failed to start admin subscription checkout", null, null,
                    Map.of("errorCode", original.getClass().getSimpleName()), false);
        } catch (RuntimeException auditFailure) {
            // Auditing must not mask the original checkout exception.
            org.slf4j.LoggerFactory.getLogger(PlatformSubscriptionCheckoutController.class)
                    .warn("Could not record failed checkout audit", auditFailure);
        }
    }

    @GetMapping("/providers")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<Map<String, String>> providers() {
        return ResponseEntity.ok(providerRegistry.availableProviders());
    }
}
