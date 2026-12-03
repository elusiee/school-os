package com.empuci.school_mgt_system.modules.finance.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.finance.dto.request.*;
import com.empuci.school_mgt_system.modules.finance.dto.response.ReceiptResponse;
import com.empuci.school_mgt_system.modules.finance.dto.response.StudentBillResponse;
import com.empuci.school_mgt_system.modules.finance.dto.response.TransactionInitResponse;
import com.empuci.school_mgt_system.modules.finance.dto.response.TransactionResponse;
import com.empuci.school_mgt_system.modules.finance.entity.StudentBill;
import com.empuci.school_mgt_system.modules.finance.entity.Transaction;
import com.empuci.school_mgt_system.modules.finance.service.FinanceService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/finance")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "payments", displayName = "payments")
public class FinanceController {

    private final FinanceService financeService;
    private final com.empuci.school_mgt_system.modules.finance.service.ReceiptStorageService receiptStorage;
    private final com.empuci.school_mgt_system.security.SecurityContextHelper securityContext;

    @GetMapping("/transactions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PAYMENT_VIEW')")
    public ResponseEntity<Page<TransactionResponse>> searchTransactions(
            @RequestParam(required = false) String reference,
            @RequestParam(required = false) UUID studentProfileId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {

        String property = java.util.List.of("createdAt", "amount", "paymentReference", "status")
                .contains(sortBy) ? sortBy : "createdAt";
        org.springframework.data.domain.Sort.Direction dir = "asc".equalsIgnoreCase(direction)
                ? org.springframework.data.domain.Sort.Direction.ASC
                : org.springframework.data.domain.Sort.Direction.DESC;
        org.springframework.data.domain.Pageable pageable =
                PageRequest.of(page, size, org.springframework.data.domain.Sort.by(dir, property));

        String cleanStatus = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        return ResponseEntity.ok(
                financeService.searchBranchTransactions(
                        reference, studentProfileId, cleanStatus, pageable
                )
        );
    }


    @PostMapping("/transactions/initialize")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PAYMENT_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "online_checkout", displayName = "online checkout")
    public ResponseEntity<TransactionInitResponse> initializeCheckout(
            @Valid @RequestBody PaystackCheckoutRequest request,
            @RequestParam(defaultValue = "PAYSTACK") String gateway) {

        AuthenticatedUser principal = (AuthenticatedUser) Objects.requireNonNull(SecurityContextHolder.getContext().getAuthentication()).getPrincipal();
        assert principal != null;
        UUID currentParentUserId = principal.userId();

        return ResponseEntity.ok(financeService.initializeCheckoutPipeline(request, currentParentUserId, gateway));
    }

    /** Idempotent server-to-server verification fallback when returning from Paystack checkout. */
    @PostMapping("/transactions/verify/{reference}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PAYMENT_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "online_checkout", displayName = "online checkout")
    public ResponseEntity<TransactionResponse> verifyCheckoutTransaction(@PathVariable String reference) {
        return ResponseEntity.ok(financeService.verifyStudentTransaction(reference));
    }

    /** Parent submits a manual bank transfer together with its proof of payment. */
    @PostMapping(value = "/manual-payments", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PAYMENT_VIEW')")
    public ResponseEntity<Void> submitManualPayment(
            @RequestParam("studentProfileId") UUID studentProfileId,
            @RequestParam("studentBillId") UUID studentBillId,
            @RequestParam("amount") BigDecimal amount,
            @RequestParam(value = "paymentReference", required = false) String paymentReference,
            @RequestPart("receipt") org.springframework.web.multipart.MultipartFile receipt) {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        UUID parentUserId = ((com.empuci.school_mgt_system.security.AuthenticatedUser) principal).userId();
        String path = receiptStorage.store(TenantContext.getOrganizationId(), receipt);
        financeService.submitManualPayment(parentUserId, studentProfileId, studentBillId, amount, paymentReference, path);
        return ResponseEntity.ok().build();
    }

    /** Accountants open the uploaded proof from the payment review screen. */
    @GetMapping("/manual-payments/{transactionId}/receipt")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PAYMENT_VIEW')")
    public ResponseEntity<byte[]> manualReceipt(@PathVariable UUID transactionId) {
        String path = financeService.getTransactionReceiptPath(transactionId);
        byte[] bytes = receiptStorage.load(path);
        String extension = path == null || !path.contains(".") ? "pdf"
                : path.substring(path.lastIndexOf('.') + 1).toLowerCase();
        String contentType = switch (extension) {
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "webp" -> "image/webp";
            default -> "application/pdf";
        };
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_TYPE, contentType)
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=receipt-" + transactionId + "." + extension)
                .body(bytes);
    }



    // Public OpenAPI Webhook Callback Endpoint: Bypasses standard JWT barriers
    @PostMapping("/webhooks/paystack")
    public ResponseEntity<Void> handlePaystackWebhook(@RequestBody byte[] rawBody,
                                                       @RequestHeader(value = "x-paystack-signature", required = false) String signature) {
        if (!financeService.isValidPaystackSignature(rawBody, signature)) {
            log.warn("Rejected Paystack webhook with invalid signature");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        Map<String, Object> payload;
        try {
            payload = financeService.parsePaystackPayload(rawBody);
        } catch (RuntimeException ex) {
            log.warn("Rejected malformed Paystack webhook payload", ex);
            return ResponseEntity.badRequest().build();
        }

        // Deconstruct standard Paystack webhook body schema mappings
        String event = (String) payload.get("event");

        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) payload.get("data");

        if (data == null) {
        log.warn("Rejected Paystack event without data");
            return ResponseEntity.badRequest().build();
        }

        String reference = (String) data.get("reference");
        if (reference == null || reference.isBlank()) return ResponseEntity.badRequest().build();
        String channel = (String) data.get("channel"); // e.g. card, bank_transfer

        // 💡 1. Extract Paystack's standard gateway response message safely
        String gatewayResponse = (String) data.get("gateway_response");
        if (gatewayResponse == null) {
            gatewayResponse = "Transaction processed by gateway"; // Fallback message
        }

        // 💡 2. HANDLE SUCCESSFUL PAYMENTS
        if ("charge.success".equals(event)) {
            log.info("Processing signed Paystack success event for reference {}", reference);

            try {
                // Pass gatewayResponse down so it's tracked or available in logs
                financeService.processPaystackWebhook(
                        reference,
                        channel != null ? channel.toUpperCase() : "UNKNOWN",
                        null,
                        gatewayResponse
                );
                log.info("Paystack payment settled for reference {}", reference);
            } catch (Exception e) {
                log.error("Paystack settlement failed for reference {}", reference, e);
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
            }
        }

        // 💡 3. HANDLE FAILED PAYMENTS (This captures card drops, insufficient funds, etc.)
        else if ("charge.failed".equals(event)) {
            try {
                financeService.processPaystackFailure(reference);
            } catch (Exception e) {
                log.error("Could not record failed Paystack payment for reference {}", reference, e);
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
            }
            log.info("Recorded failed Paystack payment for reference {}", reference);
        }

        else {
            log.info("-> WARNING: Webhook dropped out because event [" + event + "] is not handled by this application endpoint.");
        }

        return ResponseEntity.ok().build();
    }


    // Append this method to your FinanceController class

    @GetMapping("/transactions/{transactionId}/receipt")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'RECEIPT_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "receipts", displayName = "receipts")
    public ResponseEntity<ReceiptResponse> generateReceipt(
            @PathVariable UUID transactionId) {

        // Call the service to load transaction status details and structural allocation line splits
        ReceiptResponse receipt =
                financeService.compileTransactionReceipt(transactionId, "RECEIPT_VIEW");

        return ResponseEntity.ok(receipt);
    }

    @PostMapping("/transactions/{transactionId}/receipt")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'RECEIPT_GENERATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "receipts", displayName = "receipts")
    public ResponseEntity<ReceiptResponse> generateReceiptDocument(@PathVariable UUID transactionId) {
        return ResponseEntity.ok(financeService.compileTransactionReceipt(transactionId, "RECEIPT_GENERATE"));
    }

    @GetMapping("/transactions/{transactionId}/receipt/print")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'RECEIPT_PRINT')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "receipts", displayName = "receipts")
    public ResponseEntity<String> printReceipt(@PathVariable UUID transactionId) {
        ReceiptResponse receipt = financeService.compileTransactionReceipt(transactionId, "RECEIPT_PRINT");
        String body = "Receipt " + receipt.paymentReference() + "\nAmount: " + receipt.amount()
                + "\nStatus: " + receipt.status();
        return ResponseEntity.ok().header("Content-Disposition",
                "inline; filename=receipt-" + receipt.paymentReference() + ".txt").body(body);
    }


    @PostMapping("/transactions/{transactionId}/verify-manual")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PAYMENT_UPDATE')")
    public ResponseEntity<TransactionResponse> verifyManualPayment(
            @PathVariable UUID transactionId,
            @Valid @RequestBody ManualVerifyRequest request) {

        // Extract accountant userId safely out of the authenticated thread security context
        AuthenticatedUser principal = (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        UUID currentAccountantId = principal.userId();

        return ResponseEntity.ok(financeService.verifyManualTransaction(transactionId, request, currentAccountantId));
    }

    @PostMapping("/transactions/{transactionId}/reject-manual")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PAYMENT_UPDATE')")
    public ResponseEntity<Void> rejectManualPayment(
            @PathVariable UUID transactionId,
            @Valid @RequestBody ManualVerifyRequest request) {
        AuthenticatedUser principal = (AuthenticatedUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        financeService.rejectManualTransaction(transactionId, request.note(), principal.userId());
        return ResponseEntity.ok().build();
    }

    @PostMapping("/bills/generate-mass")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FEE_CREATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "mass_billing", displayName = "mass billing")
    public ResponseEntity<Map<String, String>> triggerMassInvoicing(@Valid @RequestBody MassInvoiceRequest request) {
        // Context is captured here, on the request thread. The service runs @Async,
        // where the ThreadLocal tenant/branch contexts are empty.
        financeService.generateMassTermInvoices(request, TenantContext.getOrganizationId(), BranchContext.getBranchId());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("message", "Term student bill invoices compiled and generated cleanly across active classrooms."));
    }

    @GetMapping("/bills")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FEE_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "student_billing", displayName = "student billing")
    public ResponseEntity<List<StudentBillResponse>> getStudentBills(
            @RequestParam UUID studentProfileId) {

//        UUID branchId = BranchContext.getBranchId();
        log.info("Bursary Node: Fetching outstanding invoice logs for Student: [{}]", studentProfileId);

        List<StudentBillResponse> bills = financeService.getStudentBills(studentProfileId);

        return ResponseEntity.ok(bills);
    }


}
