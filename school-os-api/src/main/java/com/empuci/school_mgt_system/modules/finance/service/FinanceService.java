package com.empuci.school_mgt_system.modules.finance.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationEntity;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.finance.dto.response.*;
import com.empuci.school_mgt_system.modules.finance.model.PaymentGatewayStrategy;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;

import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.finance.dto.request.*;
import com.empuci.school_mgt_system.modules.finance.entity.*;
import com.empuci.school_mgt_system.modules.finance.repository.*;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;

import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpEntity;

@Slf4j
@Service
@RequiredArgsConstructor
public class FinanceService {

    private final TransactionRepository transactionRepository;
    private final TransactionItemRepository itemRepository;
    private final StudentBillRepository billRepository;
    private final ObjectMapper objectMapper;
//    private final com.empuci.school_mgt_system.config.PaystackConfig paystackConfig;
    // Remove paystackConfig injection
    private final PaymentGatewayResolver gatewayResolver;

    private final org.springframework.web.client.RestTemplate restTemplate = new org.springframework.web.client.RestTemplate();
    private final ManualPaymentAuditRepository manualPaymentAuditRepository;
    private final StudentProfileRepository studentRepository;
    private final FeeStructureRepository feeStructureRepository;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final InternalNotificationRepository internalNotificationRepository;
    private final StudentBillRepository studentBillRepository;
    private final ParentStudentMappingRepository parentStudentMappingRepository;
    private final AcademicSessionRepository academicSessionRepository;
    private final TermRepository termRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityContextHelper;
    private final PortalUrlBuilder portalUrlBuilder;
    private final ParentPortalAccessService parentPortalAccess;

    private static final String PAYSTACK_INITIALIZE_URL = "https://api.paystack.co/transaction/initialize";

    

//    @Transactional
//    public TransactionInitResponse initializePaystackCheckout(PaystackCheckoutRequest request, UUID parentUserId) {
//        UUID branchId = BranchContext.getBranchId();
//
//        if (request.selectedPayments() == null || request.selectedPayments().isEmpty()) {
//            throw new IllegalArgumentException("Payment queue cannot be empty");
//        }
//
//        // Get student profile ID safely
//        UUID studentProfileId = request.selectedPayments().getFirst().studentProfileId();
//
//        User payer = userRepository.findByOrganizationIdAndId(TenantContext.getOrganizationId(), parentUserId)
//                .orElseThrow(() -> new IllegalArgumentException("Payer does not belong to the active organization"));
//
//        BigDecimal combinedTotalAmount = BigDecimal.ZERO;
//        Map<UUID, BigDecimal> allocationsByBill = new HashMap<>();
//
//        // 💡 Fix 1 & 2: Financial Hijack Guard & Over-Allocation Verification
//        for (BillPaymentAllocationRequest allocation : request.selectedPayments()) {
//            // Query the database directly to verify the real invoice state
//            StudentBill liveBill = studentBillRepository.findByIdForUpdate(allocation.studentBillId())
//                    .orElseThrow(() -> new RuntimeException("Invoice record entry not found: " + allocation.studentBillId()));
//            if (!studentProfileId.equals(allocation.studentProfileId())
//                    || !liveBill.getStudentProfile().getId().equals(studentProfileId)
//                    || !Objects.equals(liveBill.getStudentProfile().getOrganization().getId(), TenantContext.getOrganizationId())
//                    || (branchId != null && !Objects.equals(liveBill.getStudentProfile().getBranch().getId(), branchId))) {
//                throw new IllegalArgumentException("Invoice is outside the active organization, branch, or student scope");
//            }
//
//            BigDecimal remainingBalance = liveBill.getTotalAmount().subtract(liveBill.getAmountPaid());
//
//            // Validate individual item values
//            if (allocation.amountToPay().compareTo(BigDecimal.ZERO) <= 0) {
//                throw new IllegalArgumentException("Allocation amount must be greater than zero");
//            }
//
//            if (allocation.amountToPay().compareTo(remainingBalance) > 0) {
//                throw new IllegalArgumentException("Allocation amount exceeds the current outstanding invoice balance");
//            }
//
//            combinedTotalAmount = combinedTotalAmount.add(allocation.amountToPay());
//            allocationsByBill.merge(allocation.studentBillId(), allocation.amountToPay(), BigDecimal::add);
//        }
//        for (Map.Entry<UUID, BigDecimal> entry : allocationsByBill.entrySet()) {
//            StudentBill bill = studentBillRepository.findByIdForUpdate(entry.getKey()).orElseThrow();
//            BigDecimal outstanding = bill.getTotalAmount().subtract(bill.getAmountPaid());
//            if (entry.getValue().compareTo(outstanding) > 0) {
//                throw new IllegalArgumentException("Combined allocation exceeds the invoice balance");
//            }
//        }
//
//        String paymentReference = "SCH-FEE-" + UUID.randomUUID().toString().substring(0, 18).toUpperCase();
//
//        // 💡 Fix 4: Set generic ONLINE status pending gateway channel webhook verification
//        StudentProfile checkoutStudent = studentRepository.findById(studentProfileId)
//                .orElseThrow(() -> new RuntimeException("Student metadata lookup missed for profile: " + studentProfileId));
//        if (!Objects.equals(checkoutStudent.getOrganization().getId(), TenantContext.getOrganizationId())
//                || (branchId != null && !Objects.equals(checkoutStudent.getBranch().getId(), branchId))) {
//            throw new IllegalArgumentException("Student is outside the active organization or branch");
//        }
//        requireStudentResourceAccess(checkoutStudent, parentUserId, "PAYMENT_VIEW");
//        Transaction tx = Transaction.builder()
//                .organization(checkoutStudent.getOrganization())
//                .branch(checkoutStudent.getBranch())
//                .studentProfile(checkoutStudent)
//                .amount(combinedTotalAmount)
//                .status(TransactionStatus.PENDING)
//                .paymentMethod(PaymentMethod.ONLINE) // Updated generic flag
//                .paymentReference(paymentReference)
//                .paidBy(parentUserId)
//                .build();
//        transactionRepository.save(tx);
//
//        for (BillPaymentAllocationRequest allocation : request.selectedPayments()) {
//            StudentBill bill = studentBillRepository.findById(allocation.studentBillId())
//                    .orElseThrow(() -> new IllegalArgumentException("Invoice not found"));
//            if (!bill.getStudentProfile().getId().equals(studentProfileId)) {
//                throw new IllegalArgumentException("All selected invoices must belong to the same student");
//            }
//            itemRepository.save(TransactionItem.builder()
//                    .transaction(tx)
//                    .studentBill(bill)
//                    .feeStructure(bill.getFeeStructure())
//                    .amountAllocated(allocation.amountToPay())
//                    .build());
//        }
//
//        long amountInKobo = combinedTotalAmount.multiply(new BigDecimal("100")).longValueExact();
//
//        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
//        headers.setBearerAuth(paystackConfig.getSecretKey());
//        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
//
//        // 💡 Fix 3: Direct Map Mapping to eliminate escaped JSON string corruptions
//        java.util.Map<String, Object> body = java.util.Map.of(
//                "email", payer.getEmail(),
//                "amount", amountInKobo,
//                "reference", paymentReference,
//                "metadata", java.util.Map.of("transaction_id", tx.getId().toString())
//        );
//
//        org.springframework.http.HttpEntity<java.util.Map<String, Object>> entity =
//                new org.springframework.http.HttpEntity<>(body, headers);
//
//        try {
//            java.util.Map<String, Object> response = restTemplate.postForObject(
//                    PAYSTACK_INITIALIZE_URL, entity, java.util.Map.class);
//
//            assert response != null;
//            @SuppressWarnings("unchecked")
//            java.util.Map<String, Object> data = (java.util.Map<String, Object>) response.get("data");
//            String authorizationUrl = (String) data.get("authorization_url");
//
//            return new TransactionInitResponse(tx.getId(), authorizationUrl, combinedTotalAmount, paymentReference);
//
//        } catch (org.springframework.web.client.HttpClientErrorException e) {
//            throw new RuntimeException("Paystack rejected the request: " + e.getResponseBodyAsString(), e);
//        } catch (Exception e) {
//            throw new RuntimeException("Paystack API call failed: " + e.getMessage(), e);
//        }
//    }

    @Transactional
    public TransactionInitResponse initializePaystackCheckout(
            PaystackCheckoutRequest request,
            UUID parentUserId,
            String gatewayName
    ) {
        UUID orgId = TenantContext.getOrganizationId();
        UUID branchId = BranchContext.getBranchId();
        boolean parentPortalUser = parentPortalAccess.isParentPortalUser(parentUserId, orgId);

        if (request.selectedPayments() == null
                || request.selectedPayments().isEmpty()) {
            throw new IllegalArgumentException("Payment queue cannot be empty");
        }

        List<BillPaymentAllocationRequest> allocations =
                request.selectedPayments();

        // All allocations must belong to the same student.
        UUID studentProfileId = allocations.getFirst().studentProfileId();

        if (studentProfileId == null) {
            throw new IllegalArgumentException("Student profile ID is required");
        }

        User payer = userRepository
                .findByOrganizationIdAndId(orgId, parentUserId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Payer does not belong to the active organization"
                ));

        // Validate allocations and aggregate duplicate invoice IDs.
        Map<UUID, BigDecimal> allocationsByBill = new LinkedHashMap<>();
        BigDecimal combinedTotalAmount = BigDecimal.ZERO;

        for (BillPaymentAllocationRequest allocation : allocations) {
            if (allocation.studentProfileId() == null
                    || !studentProfileId.equals(allocation.studentProfileId())) {
                throw new IllegalArgumentException(
                        "All selected invoices must belong to the same student"
                );
            }

            if (allocation.studentBillId() == null) {
                throw new IllegalArgumentException("Invoice ID is required");
            }

            BigDecimal amount = allocation.amountToPay();

            if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException(
                        "Allocation amount must be greater than zero"
                );
            }

            allocationsByBill.merge(
                    allocation.studentBillId(),
                    amount,
                    BigDecimal::add
            );

            combinedTotalAmount = combinedTotalAmount.add(amount);
        }

        // Lock all unique invoices in one database query.
        Map<UUID, StudentBill> billsById =
                studentBillRepository.findAllByIdForUpdate(
                                allocationsByBill.keySet()
                        ).stream()
                        .collect(Collectors.toMap(
                                StudentBill::getId,
                                Function.identity()
                        ));

        if (billsById.size() != allocationsByBill.size()) {
            throw new IllegalArgumentException(
                    "One or more invoice records were not found"
            );
        }

        // Validate each locked invoice and its aggregated allocation.
        for (Map.Entry<UUID, BigDecimal> entry
                : allocationsByBill.entrySet()) {

            StudentBill bill = billsById.get(entry.getKey());

            if (bill == null) {
                throw new IllegalArgumentException(
                        "Invoice record entry not found: " + entry.getKey()
                );
            }

            StudentProfile billStudent = bill.getStudentProfile();

            if (billStudent == null
                    || !studentProfileId.equals(billStudent.getId())
                    || billStudent.getOrganization() == null
                    || !orgId.equals(billStudent.getOrganization().getId())
                    || (!parentPortalUser && branchId != null
                    && (billStudent.getBranch() == null
                    || !branchId.equals(billStudent.getBranch().getId())))) {
                throw new IllegalArgumentException(
                        "Invoice is outside the active organization, branch, or student scope"
                );
            }

            BigDecimal outstanding = bill.getTotalAmount()
                    .subtract(bill.getAmountPaid());

            if (outstanding.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalStateException(
                        "Invoice has an invalid negative outstanding balance"
                );
            }

            if (entry.getValue().compareTo(outstanding) > 0) {
                throw new IllegalArgumentException(
                        "Combined allocation exceeds the invoice balance"
                );
            }
        }

        // Fetch and validate the student once.
        StudentProfile checkoutStudent = studentRepository
                .findById(studentProfileId)
                .orElseThrow(() -> new RuntimeException(
                        "Student metadata lookup missed for profile: "
                                + studentProfileId
                ));

        if (checkoutStudent.getOrganization() == null
                || !orgId.equals(checkoutStudent.getOrganization().getId())
                || checkoutStudent.getBranch() == null
                || (!parentPortalUser && branchId != null
                && !branchId.equals(checkoutStudent.getBranch().getId()))) {
            throw new IllegalArgumentException(
                    "Student is outside the active organization or branch"
            );
        }

        if (parentPortalUser) {
            parentPortalAccess.requireChildAccess(parentUserId, orgId, studentProfileId);
        } else {
            requireStudentResourceAccess(
                    checkoutStudent,
                    parentUserId,
                    "PAYMENT_VIEW"
            );
        }

        // Paystack requires an integer amount in the smallest currency unit.
        long amountInKobo = combinedTotalAmount
                .multiply(new BigDecimal("100"))
                .longValueExact();

        String paymentReference = "SCH-FEE-"
                + UUID.randomUUID()
                .toString()
                .substring(0, 18)
                .toUpperCase(Locale.ROOT);

        Transaction tx = Transaction.builder()
                .organization(checkoutStudent.getOrganization())
                .branch(checkoutStudent.getBranch())
                .studentProfile(checkoutStudent)
                .amount(combinedTotalAmount)
                .status(TransactionStatus.PENDING)
                .paymentMethod(PaymentMethod.ONLINE)
                .paymentReference(paymentReference)
                .paidBy(parentUserId)
                .build();

//        tx = transactionRepository.save(tx);
        Transaction savedTx = transactionRepository.save(tx);

        // Reuse the already-locked invoices; do not query them again.
        List<TransactionItem> items = allocationsByBill.entrySet()
                .stream()
                .map(entry -> {
                    StudentBill bill = billsById.get(entry.getKey());

                    return TransactionItem.builder()
                            .transaction(savedTx)
                            .studentBill(bill)
                            .feeStructure(bill.getFeeStructure())
                            .amountAllocated(entry.getValue())
                            .build();
                })
                .toList();

        itemRepository.saveAll(items);

        // Build server-side redirect URL back to Bills so parents returning from Paystack can
        // trigger an idempotent server-to-server verification without trusting URL params.
        String slug = checkoutStudent.getOrganization() != null ? checkoutStudent.getOrganization().getSlug() : null;
        StringBuilder callbackBuilder = new StringBuilder(portalUrlBuilder.getBillsUrl(slug))
                .append("?studentId=").append(studentProfileId);
        if (request.returnTo() != null && !request.returnTo().isBlank()
                && request.returnTo().matches("^[a-zA-Z0-9_-]{1,40}$")) {
            callbackBuilder.append("&returnTo=").append(request.returnTo());
        }
        if (request.termId() != null) {
            callbackBuilder.append("&termId=").append(request.termId());
        }

        // 💡 Dynamic Strategy Resolution Injected Here instead of structural Paystack hardcoding
        PaymentGatewayStrategy targetStrategy = gatewayResolver.resolve(gatewayName);
        return targetStrategy.initializeCheckout(savedTx, payer, amountInKobo, callbackBuilder.toString());
    }

    @org.springframework.transaction.annotation.Transactional(transactionManager = "schoolTransactionManager")
    public void rejectManualTransaction(UUID transactionId, String note, UUID accountantUserId) {
        if (note == null || note.isBlank()) {
            throw new IllegalArgumentException("A rejection reason is required.");
        }
        Transaction tx = transactionRepository.findByIdForUpdate(transactionId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Transaction not found"));
        requireTransactionOwnership(tx);
        requireStudentResourceAccess(tx.getStudentProfile(), accountantUserId, "PAYMENT_UPDATE");
        if (!TransactionStatus.PENDING.equals(tx.getStatus())) {
            throw new IllegalStateException("Only pending payments can be rejected.");
        }
        User accountant = userRepository.findById(accountantUserId)
                .filter(user -> user.getOrganization() != null
                        && TenantContext.getOrganizationId().equals(user.getOrganization().getId()))
                .orElseThrow(() -> new IllegalArgumentException("Accountant not found."));
        tx.setStatus(TransactionStatus.FAILED);
        transactionRepository.save(tx);
        manualPaymentAuditRepository.save(ManualPaymentAudit.builder()
                .transaction(tx)
                .accountant(accountant)
                .note("REJECTED: " + note.trim())
                .build());
    }

    public String getTransactionReceiptPath(UUID transactionId) {
        Transaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Transaction not found"));
        requireTransactionOwnership(tx);

        UUID actorId = securityContextHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        boolean parentPortalUser = parentPortalAccess.isParentPortalUser(actorId, organizationId);
        if (parentPortalUser) {
            parentPortalAccess.requireChildAccess(actorId, organizationId, tx.getStudentProfile().getId());
        } else {
            requireStudentResourceAccess(tx.getStudentProfile(), actorId, "PAYMENT_VIEW");
        }
        return tx.getReceiptUrl();
    }

    /**
     * Records a parent's manual bank transfer with its uploaded proof. The
     * transaction stays PENDING until an accountant verifies it, and no bill
     * balance changes here.
     */
    @org.springframework.transaction.annotation.Transactional(transactionManager = "schoolTransactionManager")
    public void submitManualPayment(UUID parentUserId, UUID studentProfileId, UUID studentBillId,
                                    BigDecimal amount, String paymentReference, String receiptPath) {
        UUID orgId = TenantContext.getOrganizationId();
        if (studentProfileId == null || studentBillId == null || amount == null
                || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Student, invoice and a positive amount are required.");
        }

        StudentBill bill = studentBillRepository.findById(studentBillId)
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found."));
        StudentProfile student = bill.getStudentProfile();
        if (student == null || !studentProfileId.equals(student.getId())
                || student.getOrganization() == null
                || !orgId.equals(student.getOrganization().getId())) {
            throw new IllegalArgumentException("Invoice is outside the active organization or student.");
        }
        parentPortalAccess.requireChildAccess(parentUserId, orgId, studentProfileId);

        BigDecimal outstanding = bill.getTotalAmount().subtract(
                bill.getAmountPaid() == null ? BigDecimal.ZERO : bill.getAmountPaid());
        if (amount.compareTo(outstanding) > 0) {
            throw new IllegalArgumentException("Amount exceeds the invoice balance.");
        }

        String reference = paymentReference == null || paymentReference.isBlank()
                ? "SCH-MANUAL-" + UUID.randomUUID().toString().substring(0, 18).toUpperCase(Locale.ROOT)
                : paymentReference.trim();

        Transaction tx = Transaction.builder()
                .organization(student.getOrganization())
                .branch(student.getBranch())
                .studentProfile(student)
                .amount(amount)
                .status(TransactionStatus.PENDING)
                .paymentMethod(PaymentMethod.BANK_TRANSFER)
                .paymentReference(reference)
                .receiptUrl(receiptPath)
                .paidBy(parentUserId)
                .build();
        Transaction saved = transactionRepository.save(tx);
        itemRepository.save(TransactionItem.builder()
                .transaction(saved)
                .studentBill(bill)
                .feeStructure(bill.getFeeStructure())
                .amountAllocated(amount)
                .build());
    }


    public boolean isValidPaystackSignature(byte[] rawBody, String signature) {
        try {
            PaymentGatewayStrategy strategy = gatewayResolver.resolve("PAYSTACK");
            return strategy.isValidSignature(rawBody, signature);
        } catch (Exception ex) {
            log.error("Unable to execute strategy signature verification for Paystack", ex);
            return false;
        }
    }


    @SuppressWarnings("unchecked")
    public Map<String, Object> parsePaystackPayload(byte[] rawBody) {
        try {
            return objectMapper.readValue(rawBody, Map.class);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid Paystack JSON", ex);
        }
    }

    @Transactional
    public void processPaystackFailure(String paymentReference) {
        Transaction tx = transactionRepository.findByPaymentReferenceForUpdate(paymentReference)
                .orElseThrow(() -> new IllegalArgumentException("Transaction reference not found"));
        if (TransactionStatus.FAILED.equals(tx.getStatus())) return;
        if (!TransactionStatus.PENDING.equals(tx.getStatus())) {
            throw new IllegalStateException("Cannot mark a closed payment transaction as failed");
        }
        tx.setStatus(TransactionStatus.FAILED);
        transactionRepository.save(tx);
        log.warn("Paystack reported failed payment reference={}", paymentReference);
    }



//    @Transactional
//    public void processPaystackWebhook(String paymentReference, String actualPaymentMethod, Object customAllocationsObj, String gatewayResponse) {
//
//        // 1. Instantly trip the catch engine if Paystack passed an explicit failure event notification
//        if (gatewayResponse != null && gatewayResponse.startsWith("PAYSTACK_FAILED_EVENT: ")) {
//            String realReason = gatewayResponse.replace("PAYSTACK_FAILED_EVENT: ", "");
//            throw new RuntimeException(realReason); // This instantly jumps directly to your catch block!
//        }
//
//        // 2. Look up the pending transaction record string inside the system ledger
//        Transaction tx = transactionRepository.findByPaymentReferenceForUpdate(paymentReference)
//                .orElseThrow(() -> new RuntimeException("Transaction lookup missed for reference: " + paymentReference));
//
//        if (TransactionStatus.SUCCESSFUL.equals(tx.getStatus())) {
//            return; // Already processed, return immediately to maintain idempotent safety
//        }
//        if (!TransactionStatus.PENDING.equals(tx.getStatus())) {
//            throw new IllegalStateException("Paystack transaction is not pending");
//        }
//
//        // Inside your processPaystackWebhook method:
//        PaymentGatewayStrategy strategy = gatewayResolver.resolve("PAYSTACK");
//
//        // Use strategy signature checks and verification hooks dynamically
//        if (!strategy.verifyTransactionSettlement(paymentReference, tx)) {
//            throw new IllegalStateException("Gateway ledger verification check failed matching reference payloads.");
//        }
//
//
//        org.springframework.http.HttpHeaders verifyHeaders = new org.springframework.http.HttpHeaders();
//        verifyHeaders.setBearerAuth(paystackConfig.getSecretKey());
//        org.springframework.http.ResponseEntity<Map> verificationResponse = restTemplate.exchange(
//                "https://api.paystack.co/transaction/verify/" + paymentReference,
//                org.springframework.http.HttpMethod.GET,
//                new org.springframework.http.HttpEntity<>(verifyHeaders), Map.class);
//        Map<String, Object> verification = verificationResponse.getBody();
//        if (verification == null || !Boolean.TRUE.equals(verification.get("status"))) {
//            throw new IllegalStateException("Paystack verification failed");
//        }
//        Map<String, Object> verifiedData = (Map<String, Object>) verification.get("data");
//        if (verifiedData == null || !"success".equalsIgnoreCase(String.valueOf(verifiedData.get("status")))
//                || !paymentReference.equals(verifiedData.get("reference"))
//                || !"NGN".equalsIgnoreCase(String.valueOf(verifiedData.get("currency")))
//                || new BigDecimal(String.valueOf(verifiedData.get("amount"))).compareTo(tx.getAmount().multiply(new BigDecimal("100"))) != 0) {
//            throw new IllegalStateException("Paystack verification details do not match the pending transaction");
//        }
//
//        // 3. Update the master invoice payment container status safely
//        tx.setStatus(TransactionStatus.SUCCESSFUL);
//
//        // FOOLPROOF TRANSLATION LAYER: Safely maps Paystack channel strings to your database enum keys
//        String normalizedMethod = actualPaymentMethod != null ? actualPaymentMethod.toUpperCase().trim() : "BANK_TRANSFER";
//        if (normalizedMethod.contains("BANK") || normalizedMethod.contains("TRANSFER")) {
//            tx.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
//        } else if (normalizedMethod.contains("CARD")) {
//            tx.setPaymentMethod(PaymentMethod.CARD);
//        } else if (normalizedMethod.contains("USSD")) {
//            tx.setPaymentMethod(PaymentMethod.USSD);
//        } else {
//            tx.setPaymentMethod(PaymentMethod.ONLINE); // Updated to generic placeholder default
//        }
//
//        tx.setVerifiedAt(Instant.now());
//        transactionRepository.save(tx);
//
//        // 4. Prepare the email receipt items list
//        List<ReceiptItemResponse> emailReceiptItems = new ArrayList<>();
//        BigDecimal allocationSumTracker = BigDecimal.ZERO; // 💡 Fix 1: Sum verification initialization
//
//        // 5. Fetch complete Student Profile details
//        StudentProfile student = tx.getStudentProfile();
//        if (student == null) {
//            throw new RuntimeException("Student metadata lookup missed for transaction: " + tx.getId());
//        }
//
//        // 6. Fetch the Parent/Payer global user account details
//        User parentUser = userRepository.findById(tx.getPaidBy())
//                .orElseThrow(() -> new RuntimeException("Parent record missing for ID: " + tx.getPaidBy()));
//
//        Organization org = parentUser.getOrganization();
//        if (org == null) {
//            throw new RuntimeException("Organization context missing");
//        }
//
//        // 💡 Fix 1: Dynamic Currency Symbol Resolution from your JSONB Configuration Model
//        String currencySymbol = "₦"; // Default fallback
//        if (org.getBrandingConfig() != null && org.getBrandingConfig().containsKey("localization")) {
//            Map<String, Object> localization = (Map<String, Object>) org.getBrandingConfig().get("localization");
//            if (localization.containsKey("currencySymbol")) {
//                currencySymbol = String.valueOf(localization.get("currencySymbol"));
//            }
//        }
//
//        String formattedAmount = currencySymbol + String.format("%,.2f", tx.getAmount());
//
//        // 7. Reconstruct allocations from transaction items saved before redirecting to Paystack.
//        try {
//            List<TransactionItem> transactionItems = itemRepository.findByTransactionId(tx.getId()).stream()
//                    .sorted(Comparator.comparing(item -> item.getStudentBill().getId())).toList();
//            if (transactionItems.isEmpty()) throw new IllegalStateException("No stored payment allocations for transaction");
//            for (TransactionItem item : transactionItems) {
//                StudentBill bill = billRepository.findByIdForUpdate(item.getStudentBill().getId())
//                        .orElseThrow(() -> new RuntimeException("Target student bill row record missing"));
//
//                // Safeguard: Ensure allocation belongs to the correct branch/tenant context
//                if (!bill.getStudentProfile().getId().equals(tx.getStudentProfile().getId())) {
//                    throw new IllegalStateException("Allocation mismatch: Bill does not belong to the transaction's student profile");
//                }
//
//                BigDecimal outstanding = bill.getTotalAmount().subtract(bill.getAmountPaid());
//                if (item.getAmountAllocated().compareTo(outstanding) > 0) {
//                    throw new IllegalStateException("Stored transaction allocation exceeds current invoice balance");
//                }
//                allocationSumTracker = allocationSumTracker.add(item.getAmountAllocated());
//
//                // 8. Apply the payment. This increments amount_paid and decreases balance_due
//                BigDecimal newAmountPaid = bill.getAmountPaid().add(item.getAmountAllocated());
//                BigDecimal newBalanceDue = bill.getTotalAmount().subtract(newAmountPaid);
//
//                bill.setAmountPaid(newAmountPaid);
//                bill.setBalanceDue(newBalanceDue);
//
//                // 9. Calculate if it is a FULL payment or a PARTIAL installment step
//                if (newBalanceDue.compareTo(BigDecimal.ZERO) <= 0) {
//                    bill.setAmountPaid(bill.getTotalAmount()); // Rounding adjustments lock
//                    bill.setBalanceDue(BigDecimal.ZERO);
//                    bill.setStatus("PAID"); // Consider replacing with an enum like BillStatus.PAID
//                } else {
//                    bill.setStatus("PARTIALLY_PAID");
//                }
//                billRepository.save(bill);
//
//                FeeStructure fee = bill.getFeeStructure();
//                if (fee == null) {
//                    throw new RuntimeException("Fee structure reference missing");
//                }
//
//                emailReceiptItems.add(new ReceiptItemResponse(
//                        fee.getName(),
//                        item.getAmountAllocated()
//                ));
//            }
//
//            // 💡 Fix 2: Fraud Check - Assert that allocations sum matches the money received
//            if (allocationSumTracker.compareTo(tx.getAmount()) != 0) {
//                throw new IllegalStateException(String.format(
//                        "CRITICAL MISMATCH: Total allocations sum [₦%s] does not equal transaction settlement value [₦%s]!",
//                        allocationSumTracker, tx.getAmount()
//                ));
//            }
//
//            try {
//                // 10. GENERATE IN-APP DASHBOARD BELL NOTIFICATION RECORD
//                internalNotificationRepository.save(InternalNotificationEntity.builder()
//                        .organization(org)
//                        .branch(tx.getBranch())
//                        .title("School Fee Paid Successfully")
//                        .message("A transaction settlement of " + formattedAmount + " has been recorded for student " + student.getFirstName() + " " + student.getLastName() + ".")
//                        .targetRole("ACCOUNTANT")
//                        .isRead(false)
//                        .build());
//
//                // 11. Assemble variables inside a clean Thymeleaf map grid
//                Map<String, Object> emailVariables = new HashMap<>();
//                emailVariables.put("reference", paymentReference);
//                emailVariables.put("amountPaid", formattedAmount);
//                emailVariables.put("studentName", student.getFirstName() + " " + student.getLastName());
//                emailVariables.put("admissionNumber", student.getAdmissionNumber());
//                emailVariables.put("receiptItems", emailReceiptItems);
//
//                String schoolAdministrativeEmail = (org.getEmail() != null && !org.getEmail().isBlank()) ?
//                        org.getEmail() : "bursar@" + org.getSlug() + ".edu.ng";
//
//                // 12. Dynamic parent email delivery setup
//                notificationService.sendEmailNotification(new NotificationModel(
//                        parentUser.getEmail(),
//                        EmailContext.PAYMENT_RECEIPT,
//                        null,
//                        emailVariables
//                ), schoolAdministrativeEmail);
//            } catch (Exception e) {
//                log.error("Failed to send email notification", e);
//            }
//
//            log.info("========== WEBHOOK PROCESSED COMPLETELY SMOOTHLY ==========");
//
//        } catch (Exception e) {
//            log.error("CRITICAL WEBHOOK TRANSACTION FAILED. Initiating handling and data rollback state...", e);
//
//            // 💡 Fix 3: Safe Mapping: Use the clean parameter passed into the method, fall back to Java error only if empty
//            String failureReason = (gatewayResponse != null && !gatewayResponse.isBlank()) ?
//                    gatewayResponse : e.getLocalizedMessage();
//
//            // 💡 13. URL Embedding: Constructing an absolute path utilizing your endpoint structure
//            // Note: Since initialization expects a POST request, link the parent back to your frontend portal's checkout retry screen.
//            String portalCheckoutUrl = portalBaseUrl + "/finance/transactions/initialize";
//
//            try {
//                // 💡 14. Transaction Safeguard: Delegate to an isolated transactional block so this writes even during a rollback
//                executeFailureAlertNotifications(tx, student, parentUser, formattedAmount, failureReason, portalCheckoutUrl);
//            } catch (Exception ex) {
//                log.error("Failed to commit fallback internal alerts and parent email channels", ex);
//            }
//
//            // 💡 15. Exception Handling: Throw a runtime exception to ensure the parent transaction is rolled back, but the isolated alert notifications are committed
//            log.error("CRITICAL WEBHOOK TRANSACTION REJECTED. Initiating data rollback state...", e);
//            throw new RuntimeException("Webhook Processing Failure: " + e.getMessage(), e);
//        }
//    }

    @Transactional
    public void processPaystackWebhook(String paymentReference, String actualPaymentMethod, Object customAllocationsObj, String gatewayResponse) {

        // 1. Instantly trip the catch engine if the gateway passed an explicit failure event notification
        if (gatewayResponse != null && gatewayResponse.startsWith("PAYSTACK_FAILED_EVENT: ")) {
            String realReason = gatewayResponse.replace("PAYSTACK_FAILED_EVENT: ", "");
            throw new RuntimeException(realReason); // This instantly jumps directly to your catch block!
        }

        // 2. Look up the pending transaction record string inside the system ledger
        Transaction tx = transactionRepository.findByPaymentReferenceForUpdate(paymentReference)
                .orElseThrow(() -> new RuntimeException("Transaction lookup missed for reference: " + paymentReference));

        if (TransactionStatus.SUCCESSFUL.equals(tx.getStatus())) {
            return; // Already processed, return immediately to maintain idempotent safety
        }
        if (!TransactionStatus.PENDING.equals(tx.getStatus())) {
            throw new IllegalStateException("Payment transaction is not pending");
        }

        // 3. Resolve Paystack strategy dynamically and execute runtime ledger verification checks
        PaymentGatewayStrategy strategy = gatewayResolver.resolve("PAYSTACK");
        if (!strategy.verifyTransactionSettlement(paymentReference, tx)) {
            throw new IllegalStateException("Paystack verification details do not match the pending transaction");
        }

        reconcileVerifiedOnlineTransaction(tx, actualPaymentMethod, gatewayResponse);
    }

    /**
     * Callback verification fallback: checks Paystack server-to-server for an authorized
     * parent or staff caller, executing the same idempotent allocation pipeline as the webhook.
     * Never trusts frontend redirect parameters alone.
     */
    @Transactional
    public TransactionResponse verifyStudentTransaction(String paymentReference) {
        if (paymentReference == null || paymentReference.isBlank()) {
            throw new IllegalArgumentException("Payment reference is required.");
        }
        String cleanRef = paymentReference.trim();
        Transaction tx = transactionRepository.findByPaymentReferenceForUpdate(cleanRef)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Transaction not found"));

        requireTransactionOwnership(tx);
        UUID actorId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = TenantContext.getOrganizationId();
        boolean parentPortalUser = parentPortalAccess.isParentPortalUser(actorId, orgId);
        if (parentPortalUser) {
            parentPortalAccess.requireChildAccess(actorId, orgId, tx.getStudentProfile().getId());
        } else if (actorId != null) {
            requireStudentResourceAccess(tx.getStudentProfile(), actorId, "PAYMENT_VIEW");
        }

        if (TransactionStatus.PENDING.equals(tx.getStatus())) {
            PaymentGatewayStrategy strategy = gatewayResolver.resolve("PAYSTACK");
            if (strategy.verifyTransactionSettlement(cleanRef, tx)) {
                reconcileVerifiedOnlineTransaction(tx, "ONLINE", "Verified via payment callback");
            }
        }

        return new TransactionResponse(
                tx.getId(),
                tx.getOrganization().getId(),
                tx.getOrganization().getName(),
                tx.getBranch().getId(),
                tx.getStudentProfile().getId(),
                tx.getAmount(),
                tx.getStatus(),
                tx.getPaymentMethod(),
                tx.getPaymentReference(),
                tx.getReceiptUrl(),
                tx.getPaidBy(),
                tx.getCreatedAt(),
                tx.getVerifiedAt()
        );
    }

    private void reconcileVerifiedOnlineTransaction(Transaction tx, String actualPaymentMethod, String gatewayResponse) {
        String paymentReference = tx.getPaymentReference();
        if (TransactionStatus.SUCCESSFUL.equals(tx.getStatus())) {
            return;
        }

        // 4. Update the master invoice payment container status safely
        tx.setStatus(TransactionStatus.SUCCESSFUL);

        // FOOLPROOF TRANSLATION LAYER: Safely maps payment channel strings to your database enum keys
        String normalizedMethod = actualPaymentMethod != null ? actualPaymentMethod.toUpperCase().trim() : "BANK_TRANSFER";
        if (normalizedMethod.contains("BANK") || normalizedMethod.contains("TRANSFER")) {
            tx.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        } else if (normalizedMethod.contains("CARD")) {
            tx.setPaymentMethod(PaymentMethod.CARD);
        } else if (normalizedMethod.contains("USSD")) {
            tx.setPaymentMethod(PaymentMethod.USSD);
        } else {
            tx.setPaymentMethod(PaymentMethod.ONLINE); // Generic placeholder default
        }

        tx.setVerifiedAt(Instant.now());
        transactionRepository.save(tx);

        // 5. Prepare the email receipt items list
        List<ReceiptItemResponse> emailReceiptItems = new ArrayList<>();
        BigDecimal allocationSumTracker = BigDecimal.ZERO; // Sum verification initialization

        // 6. Fetch complete Student Profile details
        StudentProfile student = tx.getStudentProfile();
        if (student == null) {
            throw new RuntimeException("Student metadata lookup missed for transaction: " + tx.getId());
        }

        // 7. Fetch the Parent/Payer global user account details
        User parentUser = userRepository.findById(tx.getPaidBy())
                .orElseThrow(() -> new RuntimeException("Parent record missing for ID: " + tx.getPaidBy()));

        Organization org = parentUser.getOrganization();
        if (org == null) {
            throw new RuntimeException("Organization context missing");
        }

        // Dynamic Currency Symbol Resolution from your JSONB Configuration Model
        String currencySymbol = "₦"; // Default fallback
        if (org.getBrandingConfig() != null && org.getBrandingConfig().containsKey("localization")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> localization = (Map<String, Object>) org.getBrandingConfig().get("localization");
            if (localization.containsKey("currencySymbol")) {
                currencySymbol = String.valueOf(localization.get("currencySymbol"));
            }
        }

        String formattedAmount = currencySymbol + String.format("%,.2f", tx.getAmount());

        // 8. Reconstruct allocations from transaction items saved before redirecting to Paystack
        try {
            List<TransactionItem> transactionItems = itemRepository.findByTransactionId(tx.getId()).stream()
                    .sorted(Comparator.comparing(item -> item.getStudentBill().getId())).toList();
            if (transactionItems.isEmpty()) throw new IllegalStateException("No stored payment allocations for transaction");

            for (TransactionItem item : transactionItems) {
                StudentBill bill = billRepository.findByIdForUpdate(item.getStudentBill().getId())
                        .orElseThrow(() -> new RuntimeException("Target student bill row record missing"));

                // Safeguard: Ensure allocation belongs to the correct branch/tenant context
                if (!bill.getStudentProfile().getId().equals(tx.getStudentProfile().getId())) {
                    throw new IllegalStateException("Allocation mismatch: Bill does not belong to the transaction's student profile");
                }

                BigDecimal outstanding = bill.getTotalAmount().subtract(bill.getAmountPaid());
                if (item.getAmountAllocated().compareTo(outstanding) > 0) {
                    throw new IllegalStateException("Stored transaction allocation exceeds current invoice balance");
                }
                allocationSumTracker = allocationSumTracker.add(item.getAmountAllocated());

                // Apply the payment. This increments amount_paid and decreases balance_due
                BigDecimal newAmountPaid = bill.getAmountPaid().add(item.getAmountAllocated());
                BigDecimal newBalanceDue = bill.getTotalAmount().subtract(newAmountPaid);

                bill.setAmountPaid(newAmountPaid);
                bill.setBalanceDue(newBalanceDue);

                // Calculate if it is a FULL payment or a PARTIAL installment step
                if (newBalanceDue.compareTo(BigDecimal.ZERO) <= 0) {
                    bill.setAmountPaid(bill.getTotalAmount()); // Rounding adjustments lock
                    bill.setBalanceDue(BigDecimal.ZERO);
                    bill.setStatus("PAID");
                } else {
                    bill.setStatus("PARTIALLY_PAID");
                }
                billRepository.save(bill);

                FeeStructure fee = bill.getFeeStructure();
                if (fee == null) {
                    throw new RuntimeException("Fee structure reference missing");
                }

                emailReceiptItems.add(new ReceiptItemResponse(
                        fee.getName(),
                        item.getAmountAllocated()
                ));
            }

            // Fraud Check - Assert that allocations sum matches the money received
            if (allocationSumTracker.compareTo(tx.getAmount()) != 0) {
                throw new IllegalStateException(String.format(
                        "CRITICAL MISMATCH: Total allocations sum [%s%s] does not equal transaction settlement value [%s%s]!",
                        currencySymbol, allocationSumTracker, currencySymbol, tx.getAmount()
                ));
            }

            try {
                // 9. GENERATE IN-APP DASHBOARD BELL NOTIFICATION RECORD
                internalNotificationRepository.save(InternalNotificationEntity.builder()
                        .organization(org)
                        .branch(tx.getBranch())
                        .title("School Fee Paid Successfully")
                        .message("A transaction settlement of " + formattedAmount + " has been recorded for student " + student.getFirstName() + " " + student.getLastName() + ".")
                        .targetRole("ACCOUNTANT")
                        .isRead(false)
                        .build());

                // 10. Assemble variables inside a clean Thymeleaf map grid
                Map<String, Object> emailVariables = new HashMap<>();
                emailVariables.put("reference", paymentReference);
                emailVariables.put("amountPaid", formattedAmount);
                emailVariables.put("studentName", student.getFirstName() + " " + student.getLastName());
                emailVariables.put("admissionNumber", student.getAdmissionNumber());
                emailVariables.put("receiptItems", emailReceiptItems);

                String schoolAdministrativeEmail = (org.getEmail() != null && !org.getEmail().isBlank()) ?
                        org.getEmail() : "bursar@" + org.getSlug() + ".edu.ng";

                // 11. Dynamic parent email delivery setup
                notificationService.sendEmailNotification(new NotificationModel(
                        parentUser.getEmail(),
                        EmailContext.PAYMENT_RECEIPT,
                        null,
                        emailVariables
                ), schoolAdministrativeEmail);
            } catch (Exception e) {
                log.error("Failed to send email notification", e);
            }

            log.info("========== WEBHOOK PROCESSED COMPLETELY SMOOTHLY ==========");

        } catch (Exception e) {
            log.error("CRITICAL WEBHOOK TRANSACTION FAILED. Initiating handling and data rollback state...", e);

            String failureReason = (gatewayResponse != null && !gatewayResponse.isBlank()) ?
                    gatewayResponse : e.getLocalizedMessage();

            // URL Embedding: Constructing an absolute path utilizing your endpoint structure
            String portalCheckoutUrl = portalUrlBuilder.getBillsUrl(tx.getOrganization().getSlug());

            try {
                // Transaction Safeguard: Delegate to an isolated transactional block so this writes even during a rollback
                executeFailureAlertNotifications(tx, student, parentUser, formattedAmount, failureReason, portalCheckoutUrl);
            } catch (Exception ex) {
                log.error("Failed to commit fallback internal alerts and parent email channels", ex);
            }
// Exception Handling: Throw a runtime exception to ensure the parent transaction is rolled back
            throw new RuntimeException("Webhook Processing Failure: " + e.getMessage(), e);
        }
    }

                @Transactional
    public TransactionResponse verifyManualTransaction(UUID transactionId, ManualVerifyRequest request, UUID accountantUserId) {
        // 1. Fetch the targeted pending payment container item
        Transaction tx = transactionRepository.findByIdForUpdate(transactionId)
                .orElseThrow(() -> new RuntimeException("Transaction target reference missing"));
        requireTransactionOwnership(tx);
        requireStudentResourceAccess(tx.getStudentProfile(), accountantUserId, "PAYMENT_UPDATE");

        if (!TransactionStatus.PENDING.equals(tx.getStatus())) {
            throw new IllegalStateException("Data Error: This transaction has already been closed with status: " + tx.getStatus());
        }

        // 2. Map structural state properties to MANUALLY_VERIFIED
        tx.setStatus(TransactionStatus.MANUALLY_VERIFIED);
        tx.setPaymentMethod(PaymentMethod.CASH); // Can be CASH or BANK_TRANSFER as specified
        tx.setVerifiedAt(Instant.now());
        transactionRepository.save(tx);

        // 3. Write an immutable log tracking row inside the secure audit ledger
        manualPaymentAuditRepository.save(ManualPaymentAudit.builder()
                .transaction(tx)
                .accountant(userRepository.findById(accountantUserId)
                        .orElseThrow(() -> new RuntimeException("Accountant record missing")))
                .note(request.note())
                .loggedAt(Instant.now())
                .build());

        // 4. Fetch associated item details to clear off outstanding student bills row-by-row
        List<TransactionItem> items = itemRepository.findByTransactionId(tx.getId()).stream()
                .sorted(Comparator.comparing(item -> item.getStudentBill().getId())).toList();
        for (TransactionItem item : items) {
            if (item.getStudentBill() != null) {
                StudentBill bill = billRepository.findByIdForUpdate(item.getStudentBill().getId()).orElseThrow();
                if (item.getAmountAllocated().compareTo(bill.getTotalAmount().subtract(bill.getAmountPaid())) > 0)
                    throw new IllegalStateException("Manual allocation exceeds current invoice balance");

                BigDecimal newAmountPaid = bill.getAmountPaid().add(item.getAmountAllocated());
                BigDecimal newBalanceDue = bill.getTotalAmount().subtract(newAmountPaid);

                bill.setAmountPaid(newAmountPaid);
                bill.setBalanceDue(newBalanceDue);

                if (newBalanceDue.compareTo(BigDecimal.ZERO) <= 0) {
                    bill.setAmountPaid(bill.getTotalAmount());
                    bill.setBalanceDue(BigDecimal.ZERO);
                    bill.setStatus("PAID");
                } else {
                    bill.setStatus("PARTIALLY_PAID");
                }
                billRepository.save(bill);
            }
        }

        // 5. Fetch complete Student Profile details
        StudentProfile student = tx.getStudentProfile();
        if (student == null) {
            throw new RuntimeException("Student metadata lookup missed for transaction: " + tx.getId());
        }

        // 6. Fetch the Parent/Payer global user account details
        User parentUser = userRepository.findById(tx.getPaidBy())
                .orElseThrow(() -> new RuntimeException("Parent record missing for ID: " + tx.getPaidBy()));

        Organization org = parentUser.getOrganization();
        if (org == null) {
            throw new RuntimeException("Organization context missing");
        }

        // Get list of receipt items for email
        List<ReceiptItemResponse> emailReceiptItems = new ArrayList<>();
        for (TransactionItem item : items) {
            if (item.getStudentBill() != null) {
                StudentBill bill = item.getStudentBill();
                FeeStructure fee = bill.getFeeStructure();
                if (fee == null) {
                    throw new RuntimeException("Fee structure reference missing");
                }

                emailReceiptItems.add(new ReceiptItemResponse(
                        fee.getName(),
                        item.getAmountAllocated()
                ));
            }
        }

        try {
            // 11. Assemble variables inside a clean Thymeleaf map grid
            Map<String, Object> emailVariables = new HashMap<>();
            emailVariables.put("reference", tx.getPaymentReference());
            emailVariables.put("amountPaid", tx.getAmount());
            emailVariables.put("studentName", student.getFirstName() + " " + student.getLastName());
            emailVariables.put("admissionNumber", student.getAdmissionNumber());
            emailVariables.put("receiptItems", emailReceiptItems);
            emailVariables.put("portalReceiptUrl", portalUrlBuilder.getPaymentsUrl(tx.getOrganization().getSlug()));

            String schoolAdministrativeEmail = (org.getEmail() != null && !org.getEmail().isBlank()) ?
                    org.getEmail() : "bursar@" + org.getSlug() + ".edu.ng";

            // 12. Dynamic parent email delivery setup
            notificationService.sendEmailNotification(new NotificationModel(
                    parentUser.getEmail(),
                    EmailContext.PAYMENT_RECEIPT,
                    null,
                    emailVariables
            ), schoolAdministrativeEmail);
        } catch (Exception e) {
            log.error("Failed to send email notification", e);
        }

        return new TransactionResponse(
                tx.getId(),
                tx.getOrganization().getId(),
                tx.getOrganization().getName(),
                tx.getBranch().getId(),
                tx.getStudentProfile().getId(),
                tx.getAmount(),
                tx.getStatus(),
                tx.getPaymentMethod(),
                tx.getPaymentReference(),
                tx.getReceiptUrl(),
                tx.getPaidBy(),
                tx.getCreatedAt(),
                tx.getVerifiedAt()
        );

    }

    /**
     * STRATEGY 1: MASS TERM INVOICING ENGINE
     * Sweeps across the active branch student registry and bulk-generates billing invoices
     * row-by-row based on matching fee structures for the term.
     */
    @Async
    @Transactional
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(
            code = "mass_billing", displayName = "mass billing", skipWhenNoTenant = false)
    public void generateMassTermInvoices(MassInvoiceRequest request, UUID orgId, UUID branchId) {
        // orgId and branchId are passed in because this method runs @Async,
        // where the ThreadLocal tenant/branch contexts are empty.

        // The session must belong to this school, and the term to that session.
        academicSessionRepository.findByIdAndOrganizationId(request.academicSessionId(), orgId)
                .orElseThrow(() -> new RuntimeException("Academic session not found for this school"));
        Term targetTerm = termRepository.findById(request.termId())
                .orElseThrow(() -> new RuntimeException("Term not found"));
        if (!targetTerm.getAcademicSession().getId().equals(request.academicSessionId())) {
            throw new RuntimeException("Term does not belong to the given academic session");
        }

        // 1. Students on THIS branch only
        List<StudentProfile> students = studentRepository.findByBranchId(branchId);

        // Fees for this branch and term, loaded once instead of once per student
        List<FeeStructure> activeFees = feeStructureRepository.findByBranchIdAndTermId(branchId, request.termId());

        // 2. Loop through every student profile on the branch
        for (StudentProfile student : students) {
            if (student.getCurrentClassSection() == null) continue;

            // Fetch the parent section arm details to know what class level they belong to
            ClassSection section = student.getCurrentClassSection();

            // 3. Fees configured for this term were loaded above

            for (FeeStructure fee : activeFees) {
                // MATCH RULE: Fee must belong to this term AND (apply to ALL classes OR match the student's specific class level)
                if (fee.getTerm().getId().equals(request.termId()) &&
                        (fee.getClasses() == null || fee.getClasses().getId().equals(section.getClasses().getId()))) {

                    // Idempotent safety barrier check
                    Optional<StudentBill> existingBill = billRepository.findByStudentProfileId(student.getId()).stream()
                            .filter(b -> b.getFeeStructure() != null && b.getFeeStructure().getId().equals(fee.getId()))
                            .findFirst();

                    if (existingBill.isPresent()) continue;

                    // Get parent using the parent_student_mapping table to find the parent user ID
                    ParentStudentMapping mapping = parentStudentMappingRepository.findFirstByStudentProfileId(student.getId())
                            .orElseThrow(() -> new RuntimeException("Parent-student mapping not found for student ID: " + student.getId()));

                    // Get parent user details for notification purposes
                    User parentUser = mapping.getParent();
                    if (parentUser == null) {
                        throw new RuntimeException("Parent user record missing for mapping: " + mapping.getId());
                    }

                    // Get Active Session and Term
                    AcademicSession activeSession = academicSessionRepository.findByOrganizationIdAndIsCurrentTrue(orgId)
                            .orElseThrow(() -> new RuntimeException("Active session not found"));

                    Term activeTerm = (Term) termRepository.findByAcademicSessionIdAndStatus(activeSession.getId(), TermStatus.ACTIVE)
                            .orElseThrow(() -> new RuntimeException("Active term not found"));

                    billRepository.save(StudentBill.builder()
                            .studentProfile(student)
                            .feeStructure(fee)
                            .totalAmount(fee.getAmount())
                            .amountPaid(BigDecimal.ZERO)
                            .balanceDue(fee.getAmount())
                            .status("PENDING")
                            .build());

                    try{
                        // 4. Notify the parent about the new invoice via email and in-app notification (omitted for brevity)
                        internalNotificationRepository.save(InternalNotificationEntity.builder()
                                .organization(student.getOrganization())
                                .branch(student.getBranch())
                                .title("Fee Invoice Generated Successfully")
                                .message("A new fee invoice of " + fee.getAmount() + " has been generated for student " + student.getFirstName() + " " + student.getLastName() + ".")
                                .targetRole(null)
                                .targetUser(parentUser)
                                .isRead(false)
                                .build());

                        // 5. Assemble variables inside a clean Thymeleaf map grid
                        Map<String, Object> emailVariables = new HashMap<>();
                        emailVariables.put("studentName", student.getFirstName() + " " + student.getLastName());
                        emailVariables.put("admissionNumber", student.getAdmissionNumber());
                        emailVariables.put("academicTermName", activeSession.getName() + "Session" + " - " + activeTerm.getName());
                        emailVariables.put("totalAmount", fee.getAmount());
                        emailVariables.put("billItems", List.of(
                                new ReceiptItemResponse(fee.getName(), fee.getAmount())
                        ));
                        emailVariables.put("portalCheckoutUrl", portalUrlBuilder.getBillsUrl(student.getOrganization().getSlug()));

                        // 6. Dynamic parent email delivery setup
                        notificationService.sendEmailNotification(new NotificationModel(
                                parentUser.getEmail(),
                                EmailContext.FEE_INVOICE_GENERATED,
                                null,
                                emailVariables
                        ), null);
                    } catch (Exception e) {
                        log.error("Failed to send new invoice notification to parent: {}", parentUser.getEmail(), e);
                    }
                }
            }
        }
    }

    /**
     * COMPPILE TRANSACTION RECEIPT
     * Aggregates verified bank/cash payment logs and outputs an immutable structural receipt breakdown sheet.
     */
    @Transactional
    public ReceiptResponse compileTransactionReceipt(UUID transactionId, String permission) {
        // 1. Fetch the master transaction execution container row from the ledger
        Transaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new RuntimeException("Data Error: Requested transaction ledger entry does not exist: " + transactionId));
        requireTransactionOwnership(tx);
        UUID actorId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = com.empuci.school_mgt_system.security.TenantContext.getOrganizationId();
        boolean parentPortalUser = parentPortalAccess.isParentPortalUser(actorId, orgId);
        if (parentPortalUser) {
            parentPortalAccess.requireChildAccess(actorId, orgId, tx.getStudentProfile().getId());
        } else if (actorId != null) {
            requireStudentResourceAccess(tx.getStudentProfile(), actorId, permission);
        }
        UUID branchId = BranchContext.getBranchId();
        if (orgId == null || tx.getOrganization() == null || !orgId.equals(tx.getOrganization().getId())
                || (!parentPortalUser && branchId != null
                && (tx.getBranch() == null || !branchId.equals(tx.getBranch().getId())))) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Transaction not found");
        }

        // 2. CRITICAL BUSINESS RULE: Only SUCCESSFUL or MANUALLY_VERIFIED transactions can generate a receipt
        if (!TransactionStatus.SUCCESSFUL.equals(tx.getStatus()) && !TransactionStatus.MANUALLY_VERIFIED.equals(tx.getStatus())) {
            throw new IllegalStateException("Payment Required: Cannot compile an official receipt ledger for a transaction with status: " + tx.getStatus());
        }

        // 3. Load all item allocation breakdown lines bound to this single checkout payment
        List<TransactionItem> allocatedItems = itemRepository.findByTransactionId(tx.getId());
        List<ReceiptItemResponse> receiptItems = new ArrayList<>();

        // 4. Loop over allocations to extract the descriptive fee name for the receipt presentation layer
        for (TransactionItem allocation : allocatedItems) {
            FeeStructure fee = allocation.getFeeStructure();
            if (fee == null) {
                throw new RuntimeException("Data Corruption: Referenced fee configuration is missing from the catalog database");
            }

            receiptItems.add(new ReceiptItemResponse(
                    fee.getName(),
                    allocation.getAmountAllocated()
            ));
        }

        // 5. Generate a secure, deterministic tracking URL string for the school receipt file repository context
        String computedReceiptUrl = tx.getReceiptUrl() != null ? tx.getReceiptUrl() : portalUrlBuilder.getPaymentsUrl(tx.getOrganization().getSlug());

        tx.setReceiptUrl(computedReceiptUrl);

        transactionRepository.save(tx);

        // 6. Map the complete structural response directly matching your schema contracts
        return new ReceiptResponse(
                tx.getId(),
                computedReceiptUrl,
                tx.getAmount(),
                receiptItems,
                tx.getVerifiedAt() != null ? tx.getVerifiedAt() : tx.getCreatedAt(),
                tx.getPaymentMethod(),
                tx.getPaymentReference(),
                tx.getStatus(),
                tx.getStudentProfile().getFirstName() + " " + tx.getStudentProfile().getLastName()
        );
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> searchBranchTransactions(String reference,
                                                              UUID studentProfileId,
                                                              String status,
                                                              Pageable pageable) {
        UUID activeBranchId = BranchContext.getBranchId();

        String cleanReference = (reference != null && !reference.trim().isBlank())
                ? reference.trim() : null;

        boolean hasStatus = status != null && !status.isBlank();
        TransactionStatus statusFilter = TransactionStatus.PENDING;
        if (hasStatus) {
            try { statusFilter = TransactionStatus.valueOf(status.trim().toUpperCase()); }
            catch (IllegalArgumentException ignored) { hasStatus = false; }
        }

        log.info("Bursary Node: Searching ledger index for Branch: [{}], Ref Query: [{}], Student filter: [{}]",
                activeBranchId, cleanReference, studentProfileId);

        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        boolean parentPortalUser = parentPortalAccess.isParentPortalUser(userId, organizationId);

        ResourceAccess sectionAccess = parentPortalUser ? null : authorizationService.getAccessibleResourceIds(
                userId, organizationId, activeBranchId, "PAYMENT_VIEW", ResourceType.CLASS_SECTION);
        ResourceAccess studentAccess = parentPortalUser ? null : authorizationService.getAccessibleResourceIds(
                userId, organizationId, activeBranchId, "PAYMENT_VIEW", ResourceType.STUDENT);

        boolean allStudents = !parentPortalUser
                && (sectionAccess.unrestricted() || studentAccess.unrestricted());
        Set<UUID> accessibleStudentIds = parentPortalUser
                ? new HashSet<>(parentPortalAccess.linkedChildIds(userId, organizationId))
                : studentAccess.resourceIds();
        Set<UUID> accessibleSectionIds = parentPortalUser
                ? Set.of() : sectionAccess.resourceIds();
        List<UUID> sections = accessibleSectionIds.isEmpty()
                ? List.of(new UUID(0L, 0L)) : List.copyOf(accessibleSectionIds);
        List<UUID> students = accessibleStudentIds.isEmpty()
                ? List.of(new UUID(0L, 0L)) : List.copyOf(accessibleStudentIds);

        Page<Transaction> transactions = transactionRepository.searchBranchTransactions(
                organizationId,
                parentPortalUser ? null : activeBranchId,
                cleanReference,
                studentProfileId,
                hasStatus,
                statusFilter,
                allStudents,
                !accessibleStudentIds.isEmpty(),
                students,
                !accessibleSectionIds.isEmpty(),
                sections,
                pageable
        );

        // Materialize INSIDE the transaction — mapper runs while the session is open.
        List<TransactionResponse> content = transactions.getContent().stream()
                .map(transaction -> new TransactionResponse(
                        transaction.getId(),
                        transaction.getOrganization().getId(),
                        transaction.getOrganization().getName(),
                        transaction.getBranch().getId(),
                        transaction.getStudentProfile().getId(),
                        transaction.getAmount(),
                        transaction.getStatus(),
                        transaction.getPaymentMethod(),
                        transaction.getPaymentReference(),
                        transaction.getReceiptUrl(),
                        transaction.getPaidBy(),
                        transaction.getCreatedAt(),
                        transaction.getVerifiedAt()
                ))
                .toList();

        return new PageImpl<>(content, transactions.getPageable(), transactions.getTotalElements());
    }

//    public List<StudentBill> getStudentBills(UUID studentId) {
//        UUID userId = securityContextHelper.getAuthenticatedUserId();
//        UUID organizationId = TenantContext.getOrganizationId();
//        StudentProfile student = studentRepository.findById(studentId)
//                .filter(candidate -> candidate.getOrganization() != null && organizationId != null
//                        && organizationId.equals(candidate.getOrganization().getId()))
//                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
//                        org.springframework.http.HttpStatus.NOT_FOUND, "Student not found"));
//        if (BranchContext.getBranchId() != null && !BranchContext.getBranchId().equals(student.getBranch().getId()))
//            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Student not found");
//        requireStudentResourceAccess(student, userId, "FEE_VIEW");
//        return billRepository.findByStudentProfileId(studentId);
//    }


    @Transactional(readOnly = true)
    public List<StudentBillResponse> getStudentBills(UUID studentId) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID organizationId = TenantContext.getOrganizationId();
        boolean parentPortalUser = parentPortalAccess.isParentPortalUser(userId, organizationId);

        StudentProfile student = studentRepository.findById(studentId)
                .filter(candidate ->
                        candidate.getOrganization() != null
                                && organizationId != null
                                && organizationId.equals(
                                candidate.getOrganization().getId()
                        )
                )
                .orElseThrow(() ->
                        new org.springframework.web.server.ResponseStatusException(
                                org.springframework.http.HttpStatus.NOT_FOUND,
                                "Student not found"
                        )
                );

        UUID branchId = BranchContext.getBranchId();

        if (parentPortalUser) {
            parentPortalAccess.requireChildAccess(userId, organizationId, studentId);
        } else {
            if (branchId != null
                    && (student.getBranch() == null
                    || !branchId.equals(student.getBranch().getId()))) {
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND,
                        "Student not found"
                );
            }

            requireStudentResourceAccess(student, userId, "FEE_VIEW");
        }

        return billRepository.findByStudentProfileId(studentId)
                .stream()
                .map(bill -> {
                    StudentProfile billStudent = bill.getStudentProfile();
                    FeeStructure fee = bill.getFeeStructure();

                    return new StudentBillResponse(
                            bill.getId(),
                            billStudent.getId(),
                            billStudent.getAdmissionNumber(),
                            (billStudent.getFirstName() + " "
                                    + billStudent.getLastName()).trim(),
                            fee.getId(),
                            fee.getName(),
                            fee.getFeeCategory(),
                            bill.getTotalAmount(),
                            bill.getAmountPaid(),
                            bill.getBalanceDue(),
                            bill.getStatus()
                    );
                })
                .toList();
    }


    private void requireTransactionOwnership(Transaction tx) {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID branchId = BranchContext.getBranchId();
        if (organizationId == null || tx.getOrganization() == null || !organizationId.equals(tx.getOrganization().getId())
                || (branchId != null && (tx.getBranch() == null || !branchId.equals(tx.getBranch().getId())))) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Transaction not found");
        }
    }

    private void requireStudentResourceAccess(StudentProfile student, UUID userId, String permission) {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID branchId = BranchContext.getBranchId();
        if (student == null || student.getOrganization() == null || organizationId == null
                || !organizationId.equals(student.getOrganization().getId())
                || (branchId != null && (student.getBranch() == null || !branchId.equals(student.getBranch().getId())))) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Student not found");
        }
        ResourceAccess sectionAccess = authorizationService.getAccessibleResourceIds(userId, organizationId, branchId, permission, ResourceType.CLASS_SECTION);
        ResourceAccess studentAccess = authorizationService.getAccessibleResourceIds(userId, organizationId, branchId, permission, ResourceType.STUDENT);
        boolean sectionAllowed = sectionAccess.unrestricted() || (student.getCurrentClassSection() != null
                && sectionAccess.resourceIds().contains(student.getCurrentClassSection().getId()));
        boolean studentAllowed = studentAccess.unrestricted() || studentAccess.resourceIds().contains(student.getId());
        if (!sectionAllowed && !studentAllowed)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Student not found");
    }

    // 💡 Crucial Fix: Isolated method marked with REQUIRES_NEW to ensure execution bypasses the parent transaction's rollback state
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected void executeFailureAlertNotifications(Transaction tx, StudentProfile student, User parentUser, String formattedAmount, String failureReason, String portalCheckoutUrl) {
        // Generate In-app notification for the parent
        internalNotificationRepository.save(InternalNotificationEntity.builder()
                .organization(tx.getOrganization())
                .branch(tx.getBranch())
                .title("Payment Processing Error")
                .message("There was an error processing your payment for reference " + tx.getPaymentReference() + ". Please contact support.").targetRole(null)
                .targetUser(parentUser)
                .isRead(false)
                .build());// Assemble variables inside a clean Thymeleaf map grid

        Map<String, Object> emailVariables = new HashMap<>();
        emailVariables.put("studentName", student.getFirstName() + " " + student.getLastName());
        emailVariables.put("paymentReference", tx.getPaymentReference());
        emailVariables.put("amountAttempted", formattedAmount);
        emailVariables.put("failureReason", failureReason);
        emailVariables.put("portalCheckoutUrl", portalCheckoutUrl);

        // Context-ready string mapped directly to HTML template
        // Send email notification to the parent
        try {
            notificationService.sendEmailNotification(new NotificationModel(
                    parentUser.getEmail(),
                    EmailContext.PAYMENT_FAILED,
                    null,
                    emailVariables // FIX: Injected mapped grid so template parameters parse cleanly
            ), null);
        } catch (Exception e) {
            log.error("Failed to send payment failure notification to parent: {}", parentUser.getEmail(), e);
        }
    }

    @Transactional
    public TransactionInitResponse initializeCheckoutPipeline(
            PaystackCheckoutRequest request,
            UUID parentUserId,
            String gatewayName
    ) {
        if ("PAYSTACK".equalsIgnoreCase(gatewayName)) {
            return initializePaystackCheckout(request, parentUserId, gatewayName);
        }

        // This makes it easy to add other gateways later without modifying your controller!
        if ("FLUTTERWAVE".equalsIgnoreCase(gatewayName)) {
            // return initializeFlutterwaveCheckout(request, parentUserId);
        }

        throw new IllegalArgumentException("Unsupported payment gateway option: " + gatewayName);
    }

}
