package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPaymentVerifyRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentReconciliationResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformRevenueStatisticsResponse;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.PlatformPaymentManagerService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionCallbackVerificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
public class PlatformPaymentManagerController {

    private final PlatformPaymentManagerService paymentService;
    private final SubscriptionCallbackVerificationService callbackVerification;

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

    /** Read-only investigation view; no replay or retry action exists. */
    @GetMapping("/reconciliation")
    @PreAuthorize("hasAuthority('PAYMENT_VIEW')")
    public ResponseEntity<List<PlatformPaymentReconciliationResponse>> getReconciliation() {
        return ResponseEntity.ok(paymentService.getPaymentReconciliation());
    }

    @PostMapping("/{paymentId}/verify")
    @PreAuthorize("hasAuthority('PAYMENT_MANAGE')")
    public ResponseEntity<PlatformPaymentResponse> verifyPayment(
            @PathVariable UUID paymentId,
            @RequestBody @Valid PlatformPaymentVerifyRequest request,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(paymentService.verifyPaymentManual(paymentId, request, adminId(principal)));
    }

    /**
     * Fallback settlement for platform-admin checkouts whose webhook was missed.
     * The provider verifies the reference server-side; this never trusts the browser.
     */
    @PostMapping("/callback/{reference}/verify")
    @PreAuthorize("hasAuthority('PAYMENT_MANAGE')")
    public ResponseEntity<Void> verifyCallbackPayment(
            @PathVariable String reference,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        callbackVerification.verify(null, reference, adminId(principal));
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{paymentId}/reject")
    @PreAuthorize("hasAuthority('PAYMENT_MANAGE')")
    public ResponseEntity<PlatformPaymentResponse> rejectPayment(
            @PathVariable UUID paymentId,
            @RequestBody @Valid com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPaymentRejectRequest request,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(paymentService.rejectPaymentManual(paymentId, request, adminId(principal)));
    }

    @PostMapping("/{paymentId}/refund")
    @PreAuthorize("hasAuthority('PAYMENT_MANAGE')")
    public ResponseEntity<PlatformPaymentResponse> refundPayment(
            @PathVariable UUID paymentId, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(paymentService.processRefundManual(paymentId, adminId(principal)));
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

    private static UUID adminId(AdminAuthenticatedUser principal) {
        return principal == null ? null : principal.adminId();
    }
}
