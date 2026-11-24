package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformCreditTopUpRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformCreditWalletResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformCreditManagerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/credits")
@RequiredArgsConstructor
public class PlatformCreditManagerController {

    private final PlatformCreditManagerService creditService;

    @GetMapping("/credit-wallets")
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ResponseEntity<List<PlatformCreditWalletResponse>> getAllWallets() {
        return ResponseEntity.ok(creditService.getAllCreditWallets());
    }

    @GetMapping("/credit-wallets/{organizationId}")
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ResponseEntity<PlatformCreditWalletResponse> getWalletByOrg(@PathVariable UUID organizationId) {
        return ResponseEntity.ok(creditService.getWalletByOrganizationId(organizationId));
    }

    @PostMapping("/organizations/{id}/credits")
    @PreAuthorize("hasAuthority('PAYMENT_MANAGE')")
    public ResponseEntity<PlatformCreditWalletResponse> allocateCredits(
            @PathVariable UUID id,
            @RequestBody @Valid PlatformCreditTopUpRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(creditService.topUpCredits(id, request));
    }

    @GetMapping("/credit-transactions")
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ResponseEntity<List<PlatformCreditWalletResponse>> getCreditTransactionsSummary() {
        return ResponseEntity.ok(creditService.getAllCreditWallets());
    }

}
