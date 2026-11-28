package com.empuci.school_mgt_system.modules.subscriptionbilling.controller;

import com.empuci.school_mgt_system.modules.subscriptionbilling.api.SubscriptionPaymentProvider;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.WebhookPayload;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionPaymentProviderRegistry;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionSettlementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Server-to-server webhook endpoint. Explicitly public (signature-verified),
 * excluded from the browser-origin filter and tenant/branch interceptors.
 */
@RestController
@RequestMapping("/api/v1/public/billing/webhooks")
@RequiredArgsConstructor
public class SubscriptionWebhookController {

    private final SubscriptionPaymentProviderRegistry providerRegistry;
    private final SubscriptionSettlementService settlementService;

    @PostMapping("/{providerCode}")
    public ResponseEntity<Void> handle(
            @PathVariable String providerCode,
            @RequestBody byte[] rawBody,
            @RequestHeader(value = "x-subscription-signature", required = false) String signature,
            @RequestHeader(value = "x-paystack-signature", required = false) String paystackSignature,
            @RequestHeader(value = "Paystack-Signature", required = false) String paystackSignatureV2) {
        SubscriptionPaymentProvider provider = providerRegistry.resolve(providerCode);
        // Prefer the current signed-secret header; fall back to the deprecated headers.
        String supplied = signature != null && !signature.isBlank()
                ? signature
                : (paystackSignatureV2 != null && !paystackSignatureV2.isBlank()
                    ? paystackSignatureV2 : paystackSignature);
        if (rawBody.length == 0 || !provider.isValidWebhookSignature(rawBody, supplied)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        WebhookPayload payload;
        try {
            payload = provider.parseWebhook(rawBody);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().build();
        }
        settlementService.settle(provider.code(), payload);
        return ResponseEntity.ok().build();
    }
}
