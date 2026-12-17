package com.empuci.school_mgt_system.modules.finance.controller;

import com.empuci.school_mgt_system.modules.finance.dto.request.SchoolCurrencyRequest;
import com.empuci.school_mgt_system.modules.finance.dto.request.SchoolPaymentSettingsRequest;
import com.empuci.school_mgt_system.modules.finance.dto.response.PaymentInstructionsResponse;
import com.empuci.school_mgt_system.modules.finance.dto.response.SchoolCurrencyResponse;
import com.empuci.school_mgt_system.modules.finance.dto.response.SchoolPaymentSettingsResponse;
import com.empuci.school_mgt_system.modules.finance.service.SchoolCurrencyService;
import com.empuci.school_mgt_system.modules.finance.service.SchoolPaymentSettingsService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** School-admin configuration and the parent-safe view of the same settings. */
@RestController
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresActiveSubscription(
        displayName = "payment settings")
public class SchoolPaymentSettingsController {

    private final SchoolPaymentSettingsService service;
    private final SchoolCurrencyService currencyService;
    private final SecurityContextHelper securityContext;

    @GetMapping("/finance/payment-settings")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<SchoolPaymentSettingsResponse> get() {
        return ResponseEntity.ok(service.get(organizationId()));
    }

    @PutMapping("/finance/payment-settings")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<SchoolPaymentSettingsResponse> save(
            @Valid @RequestBody SchoolPaymentSettingsRequest request) {
        return ResponseEntity.ok(service.save(organizationId(), request));
    }

    /** Parents see only the bank details they need to make a transfer. */
    @GetMapping("/finance/payment-instructions")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<PaymentInstructionsResponse> instructions() {
        return ResponseEntity.ok(service.instructions(organizationId()));
    }

    @GetMapping("/finance/school-currency")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<SchoolCurrencyResponse> currency() {
        SchoolCurrencyService.Currency c = currencyService.get(organizationId());
        return ResponseEntity.ok(new SchoolCurrencyResponse(c.code(), c.symbol(), c.locale()));
    }

    @PutMapping("/finance/school-currency")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<SchoolCurrencyResponse> saveCurrency(
            @Valid @RequestBody SchoolCurrencyRequest request) {
        SchoolCurrencyService.Currency c = currencyService.save(organizationId(), request.currency());
        return ResponseEntity.ok(new SchoolCurrencyResponse(c.code(), c.symbol(), c.locale()));
    }

    private UUID organizationId() {
        return securityContext.getAuthenticatedOrganizationId();
    }
}
