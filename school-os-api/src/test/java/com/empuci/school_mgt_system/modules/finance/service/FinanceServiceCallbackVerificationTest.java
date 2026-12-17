package com.empuci.school_mgt_system.modules.finance.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.finance.dto.response.TransactionResponse;
import com.empuci.school_mgt_system.modules.finance.entity.*;
import com.empuci.school_mgt_system.modules.finance.model.PaymentGatewayStrategy;
import com.empuci.school_mgt_system.modules.finance.repository.*;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class FinanceServiceCallbackVerificationTest {

    private static final UUID ORG_ID = UUID.randomUUID();
    private static final UUID BRANCH_ID = UUID.randomUUID();
    private static final UUID STUDENT_ID = UUID.randomUUID();
    private static final UUID PARENT_ID = UUID.randomUUID();

    @Mock private TransactionRepository transactionRepository;
    @Mock private TransactionItemRepository itemRepository;
    @Mock private StudentBillRepository billRepository;
    @Mock private PaymentGatewayResolver gatewayResolver;
    @Mock private PaymentGatewayStrategy paystackStrategy;
    @Mock private ManualPaymentAuditRepository manualAuditRepository;
    @Mock private StudentProfileRepository studentRepository;
    @Mock private FeeStructureRepository feeStructureRepository;
    @Mock private NotificationService notificationService;
    @Mock private UserRepository userRepository;
    @Mock private InternalNotificationRepository internalNotificationRepository;
    @Mock private ParentStudentMappingRepository parentStudentMappingRepository;
    @Mock private AcademicSessionRepository academicSessionRepository;
    @Mock private TermRepository termRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private SecurityContextHelper securityContextHelper;
    @Mock private PortalUrlBuilder portalUrlBuilder;
    @Mock private ParentPortalAccessService parentPortalAccess;

    private FinanceService financeService;
    private Transaction pendingTx;
    private StudentBill bill;

    @BeforeEach
    void setUp() {
        financeService = new FinanceService(
                transactionRepository, itemRepository, billRepository, new ObjectMapper(), gatewayResolver,
                manualAuditRepository, studentRepository, feeStructureRepository, notificationService,
                userRepository, internalNotificationRepository, billRepository, parentStudentMappingRepository,
                academicSessionRepository, termRepository, authorizationService, securityContextHelper,
                portalUrlBuilder, parentPortalAccess);

        Organization org = Organization.builder().id(ORG_ID).name("Greenfield").slug("greenfield").build();
        Branch branch = Branch.builder().id(BRANCH_ID).organization(org).name("Main").build();
        StudentProfile student = StudentProfile.builder().id(STUDENT_ID).organization(org).branch(branch)
                .firstName("Ada").lastName("Obi").admissionNumber("GFA/001").build();
        User parent = User.builder().id(PARENT_ID).organization(org).email("parent@test.com").build();
        FeeStructure fee = FeeStructure.builder().id(UUID.randomUUID()).organization(org).name("Tuition").build();
        bill = StudentBill.builder().id(UUID.randomUUID()).studentProfile(student).feeStructure(fee)
                .totalAmount(new BigDecimal("100000")).amountPaid(BigDecimal.ZERO)
                .balanceDue(new BigDecimal("100000")).status("PENDING").build();
        pendingTx = Transaction.builder().id(UUID.randomUUID()).organization(org).branch(branch)
                .studentProfile(student).amount(new BigDecimal("100000")).status(TransactionStatus.PENDING)
                .paymentMethod(PaymentMethod.ONLINE).paymentReference("SCH-FEE-123456").paidBy(PARENT_ID).build();

        TenantContext.setOrganizationId(ORG_ID);
        BranchContext.setBranchId(null);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(PARENT_ID);
        when(parentPortalAccess.isParentPortalUser(PARENT_ID, ORG_ID)).thenReturn(true);
        when(transactionRepository.findByPaymentReferenceForUpdate("SCH-FEE-123456")).thenReturn(Optional.of(pendingTx));
        when(gatewayResolver.resolve("PAYSTACK")).thenReturn(paystackStrategy);
        when(userRepository.findById(PARENT_ID)).thenReturn(Optional.of(parent));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void unverifiedCallbackLeavesTransactionPendingAndBillsUnchanged() {
        when(paystackStrategy.verifyTransactionSettlement("SCH-FEE-123456", pendingTx)).thenReturn(false);

        TransactionResponse response = financeService.verifyStudentTransaction("SCH-FEE-123456");

        assertEquals(TransactionStatus.PENDING, response.status());
        assertEquals(new BigDecimal("100000"), bill.getBalanceDue());
        assertEquals("PENDING", bill.getStatus());
        verify(billRepository, never()).save(any());
    }

    @Test
    void verifiedCallbackSettlesBillOnceAndDuplicateCallIsIdempotent() {
        TransactionItem item = TransactionItem.builder()
                .id(UUID.randomUUID()).transaction(pendingTx).studentBill(bill)
                .feeStructure(bill.getFeeStructure()).amountAllocated(new BigDecimal("100000")).build();
        when(paystackStrategy.verifyTransactionSettlement("SCH-FEE-123456", pendingTx)).thenReturn(true);
        when(itemRepository.findByTransactionId(pendingTx.getId())).thenReturn(List.of(item));
        when(billRepository.findByIdForUpdate(bill.getId())).thenReturn(Optional.of(bill));

        TransactionResponse first = financeService.verifyStudentTransaction("SCH-FEE-123456");
        assertEquals(TransactionStatus.SUCCESSFUL, first.status());
        assertEquals("PAID", bill.getStatus());
        assertEquals(BigDecimal.ZERO, bill.getBalanceDue());
        assertEquals(new BigDecimal("100000"), bill.getAmountPaid());

        // Second call (e.g. webhook arriving after callback) must not re-allocate
        TransactionResponse second = financeService.verifyStudentTransaction("SCH-FEE-123456");
        assertEquals(TransactionStatus.SUCCESSFUL, second.status());
        assertEquals(new BigDecimal("100000"), bill.getAmountPaid());
        verify(billRepository, times(1)).save(bill);
    }

    @Test
    void manualReceiptPathRequiresTenantOwnership() {
        UUID foreignOrgId = UUID.randomUUID();
        Organization foreignOrg = Organization.builder().id(foreignOrgId).build();
        Transaction foreignTransaction = Transaction.builder()
                .id(UUID.randomUUID())
                .organization(foreignOrg)
                .branch(Branch.builder().id(UUID.randomUUID()).organization(foreignOrg).build())
                .studentProfile(StudentProfile.builder().id(UUID.randomUUID()).organization(foreignOrg).build())
                .receiptUrl(foreignOrgId + "/" + UUID.randomUUID() + ".pdf")
                .build();
        when(transactionRepository.findById(foreignTransaction.getId())).thenReturn(Optional.of(foreignTransaction));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> financeService.getTransactionReceiptPath(foreignTransaction.getId()));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(parentPortalAccess, never()).isParentPortalUser(any(), any());
    }

    @Test
    void manualReceiptPathRequiresParentLinkedChild() {
        UUID receiptId = UUID.randomUUID();
        pendingTx.setReceiptUrl(ORG_ID + "/" + UUID.randomUUID() + ".pdf");
        when(transactionRepository.findById(receiptId)).thenReturn(Optional.of(pendingTx));
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Not linked"))
                .when(parentPortalAccess).requireChildAccess(PARENT_ID, ORG_ID, STUDENT_ID);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> financeService.getTransactionReceiptPath(receiptId));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(parentPortalAccess).requireChildAccess(PARENT_ID, ORG_ID, STUDENT_ID);
    }

    @Test
    void manualReceiptPathRequiresStaffPaymentResourceAccess() {
        UUID staffId = UUID.randomUUID();
        UUID receiptId = UUID.randomUUID();
        when(transactionRepository.findById(receiptId)).thenReturn(Optional.of(pendingTx));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(staffId);
        when(parentPortalAccess.isParentPortalUser(staffId, ORG_ID)).thenReturn(false);
        when(authorizationService.getAccessibleResourceIds(
                staffId, ORG_ID, null, "PAYMENT_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(false, Set.of()));
        when(authorizationService.getAccessibleResourceIds(
                staffId, ORG_ID, null, "PAYMENT_VIEW", ResourceType.STUDENT))
                .thenReturn(new ResourceAccess(false, Set.of()));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> financeService.getTransactionReceiptPath(receiptId));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void manualReceiptPathAllowsLinkedParentAndUnrestrictedStaff() {
        UUID receiptId = UUID.randomUUID();
        String path = ORG_ID + "/" + UUID.randomUUID() + ".pdf";
        pendingTx.setReceiptUrl(path);
        when(transactionRepository.findById(receiptId)).thenReturn(Optional.of(pendingTx));

        assertEquals(path, financeService.getTransactionReceiptPath(receiptId));
        verify(parentPortalAccess).requireChildAccess(PARENT_ID, ORG_ID, STUDENT_ID);

        UUID staffId = UUID.randomUUID();
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(staffId);
        when(parentPortalAccess.isParentPortalUser(staffId, ORG_ID)).thenReturn(false);
        when(authorizationService.getAccessibleResourceIds(
                staffId, ORG_ID, null, "PAYMENT_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(true, Set.of()));
        when(authorizationService.getAccessibleResourceIds(
                staffId, ORG_ID, null, "PAYMENT_VIEW", ResourceType.STUDENT))
                .thenReturn(new ResourceAccess(true, Set.of()));

        assertEquals(path, financeService.getTransactionReceiptPath(receiptId));
    }

    @Test
    void manualPaymentRejectionRequiresTenantOwnership() {
        UUID foreignOrgId = UUID.randomUUID();
        Organization foreignOrg = Organization.builder().id(foreignOrgId).build();
        Transaction foreignTransaction = Transaction.builder()
                .id(UUID.randomUUID())
                .organization(foreignOrg)
                .branch(Branch.builder().id(UUID.randomUUID()).organization(foreignOrg).build())
                .studentProfile(StudentProfile.builder().id(UUID.randomUUID()).organization(foreignOrg).build())
                .status(TransactionStatus.PENDING)
                .build();
        when(transactionRepository.findByIdForUpdate(foreignTransaction.getId()))
                .thenReturn(Optional.of(foreignTransaction));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> financeService.rejectManualTransaction(foreignTransaction.getId(), "Duplicate", PARENT_ID));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(transactionRepository, never()).save(foreignTransaction);
        verify(manualAuditRepository, never()).save(any());
    }

    @Test
    void manualPaymentRejectionRequiresPaymentUpdateResourceAccess() {
        when(transactionRepository.findByIdForUpdate(pendingTx.getId())).thenReturn(Optional.of(pendingTx));
        when(authorizationService.getAccessibleResourceIds(
                PARENT_ID, ORG_ID, null, "PAYMENT_UPDATE", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(false, Set.of()));
        when(authorizationService.getAccessibleResourceIds(
                PARENT_ID, ORG_ID, null, "PAYMENT_UPDATE", ResourceType.STUDENT))
                .thenReturn(new ResourceAccess(false, Set.of()));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> financeService.rejectManualTransaction(pendingTx.getId(), "Duplicate", PARENT_ID));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(transactionRepository, never()).save(pendingTx);
        verify(manualAuditRepository, never()).save(any());
    }

    @Test
    void manualPaymentRejectionAllowsAuthorizedAccountant() {
        when(transactionRepository.findByIdForUpdate(pendingTx.getId())).thenReturn(Optional.of(pendingTx));
        when(authorizationService.getAccessibleResourceIds(
                PARENT_ID, ORG_ID, null, "PAYMENT_UPDATE", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(true, Set.of()));
        when(authorizationService.getAccessibleResourceIds(
                PARENT_ID, ORG_ID, null, "PAYMENT_UPDATE", ResourceType.STUDENT))
                .thenReturn(new ResourceAccess(true, Set.of()));

        financeService.rejectManualTransaction(pendingTx.getId(), "Duplicate", PARENT_ID);

        assertEquals(TransactionStatus.FAILED, pendingTx.getStatus());
        verify(transactionRepository).save(pendingTx);
        verify(manualAuditRepository).save(any());
    }
}
