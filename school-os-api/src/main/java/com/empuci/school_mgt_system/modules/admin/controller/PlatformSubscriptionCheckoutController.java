package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.SubscriptionCheckoutRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.SubscriptionCheckoutResponse;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionCheckoutService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionPaymentProviderRegistry;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Admin-triggered subscription checkout. Provider selection is data, not code. */
@RestController
@RequestMapping("/subscription-checkout")
@RequiredArgsConstructor
public class PlatformSubscriptionCheckoutController {

    private final SubscriptionCheckoutService checkoutService;
    private final SubscriptionPaymentProviderRegistry providerRegistry;

    @PostMapping
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<SubscriptionCheckoutResponse> checkout(
            @Valid @RequestBody SubscriptionCheckoutRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(checkoutService.checkout(request));
    }

    @GetMapping("/providers")
    @PreAuthorize("hasAuthority('SUBSCRIPTION_MANAGE')")
    public ResponseEntity<Map<String, String>> providers() {
        return ResponseEntity.ok(providerRegistry.availableProviders());
    }
}
