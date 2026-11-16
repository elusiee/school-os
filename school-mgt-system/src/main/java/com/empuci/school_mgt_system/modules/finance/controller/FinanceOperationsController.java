package com.empuci.school_mgt_system.modules.finance.controller;

import com.empuci.school_mgt_system.modules.finance.dto.*;
import com.empuci.school_mgt_system.modules.finance.service.FinanceOperationsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/finance")
@RequiredArgsConstructor
public class FinanceOperationsController {
    private final FinanceOperationsService service;

    @PostMapping("/payments")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PAYMENT_RECORD')")
    public ResponseEntity<PaymentResponse> record(@Valid @RequestBody PaymentRecordRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.record(request));
    }
    @PostMapping("/payments/{id}/reverse")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PAYMENT_REVERSE')")
    public PaymentResponse reverse(@PathVariable UUID id, @Valid @RequestBody PaymentAdjustmentRequest request) {
        return service.reverse(id, request);
    }
    @PostMapping("/payments/{id}/refund")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PAYMENT_REFUND')")
    public PaymentResponse refund(@PathVariable UUID id, @Valid @RequestBody PaymentAdjustmentRequest request) {
        return service.refund(id, request);
    }
    @GetMapping("/reports")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FINANCIAL_REPORT_VIEW')")
    public FinancialReportResponse report() { return service.report(); }
}
