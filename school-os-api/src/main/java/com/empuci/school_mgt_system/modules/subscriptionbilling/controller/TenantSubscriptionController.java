package com.empuci.school_mgt_system.modules.subscriptionbilling.controller;

import com.empuci.school_mgt_system.modules.admin.dto.response.SubscriptionCheckoutResponse;
import com.empuci.school_mgt_system.modules.subscriptionbilling.dto.TenantCheckoutRequest;
import com.empuci.school_mgt_system.modules.subscriptionbilling.dto.TenantPaymentResponse;
import com.empuci.school_mgt_system.modules.subscriptionbilling.dto.TenantPlanResourceResponse;
import com.empuci.school_mgt_system.modules.subscriptionbilling.dto.TenantPlanResponse;
import com.empuci.school_mgt_system.modules.subscriptionbilling.dto.TenantSubscriptionResponse;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionCallbackVerificationService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.TenantSubscriptionService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Self-serve subscription endpoints for a school. The organization is read from
 * the authenticated token, never from the URL.
 */
@RestController
@RequestMapping("/subscription")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class TenantSubscriptionController {

    private final TenantSubscriptionService service;
    private final SecurityContextHelper securityContext;
    private final SubscriptionCallbackVerificationService callbackVerification;

    @GetMapping("/current")
    public ResponseEntity<TenantSubscriptionResponse> current() {
        // No subscription is a valid state, not a missing resource. Return 200/null so
        // the school page can render the "no plan yet" state instead of a 404 error.
        return ResponseEntity.ok(service.current(securityContext.getAuthenticatedOrganizationId()).orElse(null));
    }

    @GetMapping("/plans")
    public ResponseEntity<List<TenantPlanResponse>> plans() {
        return ResponseEntity.ok(service.plans());
    }

    @GetMapping("/resources")
    public ResponseEntity<List<TenantPlanResourceResponse>> resources() {
        return ResponseEntity.ok(service.resources(securityContext.getAuthenticatedOrganizationId()));
    }

    @GetMapping("/payments")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_VIEW')")
    public ResponseEntity<List<TenantPaymentResponse>> payments() {
        return ResponseEntity.ok(service.payments(securityContext.getAuthenticatedOrganizationId()));
    }

    @GetMapping("/providers")
    public ResponseEntity<Map<String, String>> providers() {
        return ResponseEntity.ok(service.providers());
    }

    /**
     * Fallback settlement when a webhook was missed. The organization comes from
     * the JWT; a reference belonging to another school is never settled here.
     */
    @PostMapping("/payments/{reference}/verify")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<Void> verifyPayment(@PathVariable String reference) {
        callbackVerification.verify(securityContext.getAuthenticatedOrganizationId(), reference);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/checkout")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<SubscriptionCheckoutResponse> checkout(@Valid @RequestBody TenantCheckoutRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.checkout(securityContext.getAuthenticatedOrganizationId(), request));
    }
}
