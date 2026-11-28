package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentEventResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformPaymentManagerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Read-only, sanitized view of the subscription webhook event ledger. */
@RestController
@RequestMapping("/payment-events")
@RequiredArgsConstructor
public class PlatformPaymentEventController {

    private final PlatformPaymentManagerService paymentService;

    @GetMapping
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ResponseEntity<List<PlatformPaymentEventResponse>> list(
            @RequestParam(required = false) String provider,
            @RequestParam(required = false) String providerReference,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) Boolean processed,
            @RequestParam(required = false) Boolean unprocessed) {
        return ResponseEntity.ok(paymentService.getPaymentEvents(
                provider, providerReference, status, organizationId, processed, unprocessed));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ResponseEntity<PlatformPaymentEventResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(paymentService.getPaymentEventById(id));
    }
}
