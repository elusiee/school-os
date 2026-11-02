package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPaymentVerifyRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformRevenueStatisticsResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformPaymentManagerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
public class PlatformPaymentManagerController {

    private final PlatformPaymentManagerService paymentService;

    @GetMapping
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ResponseEntity<List<PlatformPaymentResponse>> getAllPayments() {
        return ResponseEntity.ok(paymentService.getAllPayments());
    }

    @GetMapping("/{paymentId}")
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ResponseEntity<PlatformPaymentResponse> getById(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(paymentService.getPaymentById(paymentId));
    }

    @GetMapping("/organization/{organizationId}")
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ResponseEntity<List<PlatformPaymentResponse>> getByOrganizationId(@PathVariable UUID organizationId) {
        return ResponseEntity.ok(paymentService.getPaymentsByOrganizationId(organizationId));
    }

    @PostMapping("/{paymentId}/verify")
    @PreAuthorize("hasAuthority('PAYMENT_MANAGE')")
    public ResponseEntity<PlatformPaymentResponse> verifyPayment(
            @PathVariable UUID paymentId,
            @RequestBody @Valid PlatformPaymentVerifyRequest request) {
        return ResponseEntity.ok(paymentService.verifyPaymentManual(paymentId, request));
    }

    @PostMapping("/{paymentId}/refund")
    @PreAuthorize("hasAuthority('PAYMENT_MANAGE')")
    public ResponseEntity<PlatformPaymentResponse> refundPayment(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(paymentService.processRefundManual(paymentId));
    }

    @GetMapping("/statistics")
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ResponseEntity<PlatformRevenueStatisticsResponse> getStatistics() {
        return ResponseEntity.ok(paymentService.getRevenueStatistics());
    }

    @GetMapping("/revenue")
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ResponseEntity<PlatformRevenueStatisticsResponse> getRevenueDataAlias() {
        return ResponseEntity.ok(paymentService.getRevenueStatistics());
    }

}
