package com.empuci.school_mgt_system.modules.finance.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.finance.dto.PaymentRecordRequest;
import com.empuci.school_mgt_system.modules.finance.entity.PaymentMethod;
import com.empuci.school_mgt_system.modules.finance.entity.Transaction;
import com.empuci.school_mgt_system.modules.finance.entity.TransactionStatus;
import com.empuci.school_mgt_system.modules.finance.repository.ManualPaymentAuditRepository;
import com.empuci.school_mgt_system.modules.finance.repository.PaymentAdjustmentRepository;
import com.empuci.school_mgt_system.modules.finance.repository.TransactionRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class FinanceOperationsServiceResourceScopeTest {
    private final TransactionRepository transactions = mock(TransactionRepository.class);
    private final PaymentAdjustmentRepository adjustments = mock(PaymentAdjustmentRepository.class);
    private final ManualPaymentAuditRepository manualAudits = mock(ManualPaymentAuditRepository.class);
    private final StudentProfileRepository students = mock(StudentProfileRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final SecurityContextHelper security = mock(SecurityContextHelper.class);
    private final AuditService audit = mock(AuditService.class);
    private final AuthorizationService authorization = mock(AuthorizationService.class);
    private final FinanceOperationsService service = new FinanceOperationsService(
            transactions, adjustments, manualAudits, students, users, security, audit, authorization);

    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final UUID allowedSectionId = UUID.randomUUID();
    private final UUID otherSectionId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID allowedStudentId = UUID.randomUUID();

    private Organization organization;
    private Branch campus;
    private StudentProfile student;

    @BeforeEach void setUp() {
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
    }

    @AfterEach void cleanup() {
        TenantContext.clear();
        BranchContext.clear();
    }

    private PaymentRecordRequest request() {
        return new PaymentRecordRequest(studentId, new BigDecimal("125.00"), PaymentMethod.CASH, "MANUAL-TEST-1", "cash");
    }

    private void stubCommon() {
        organization = Organization.builder().id(orgId).name("School").slug("school").build();
        campus = Branch.builder().id(branchId).name("Main").build();
        ClassSection otherSection = ClassSection.builder().id(otherSectionId).build();
        student = StudentProfile.builder().id(studentId).organization(organization).branch(campus)
                .currentClassSection(otherSection).admissionNumber("AD-1").firstName("Ada").lastName("Okafor").build();
        User actor = User.builder().id(actorId).organization(organization).email("accountant@school.test").build();

        when(security.getAuthenticatedUserId()).thenReturn(actorId);
        when(users.findById(actorId)).thenReturn(Optional.of(actor));
        when(students.findByIdAndBranchId(studentId, branchId)).thenReturn(Optional.of(student));
        when(transactions.findByPaymentReference(anyString())).thenReturn(Optional.empty());
        when(transactions.save(any(Transaction.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private Transaction transaction(StudentProfile owner, BigDecimal amount) {
        return Transaction.builder().id(UUID.randomUUID()).organization(organization).branch(campus)
                .studentProfile(owner).amount(amount).status(TransactionStatus.SUCCESSFUL)
                .paymentMethod(PaymentMethod.CASH).paymentReference("REF-" + UUID.randomUUID()).build();
    }

    private void stubAccess(String permission, ResourceAccess sections, ResourceAccess studentsAccess) {
        when(authorization.getAccessibleResourceIds(actorId, orgId, branchId, permission, ResourceType.CLASS_SECTION))
                .thenReturn(sections);
        when(authorization.getAccessibleResourceIds(actorId, orgId, branchId, permission, ResourceType.STUDENT))
                .thenReturn(studentsAccess);
    }

    @Test
    void scopedFinanceUserCannotRecordPaymentForAnotherSectionsStudent() {
        stubCommon();
        stubAccess("PAYMENT_RECORD", new ResourceAccess(false, Set.of(allowedSectionId)),
                new ResourceAccess(false, Set.of()));

        ResponseStatusException thrown = catchThrowableOfType(ResponseStatusException.class,
                () -> service.record(request()));

        assertThat(thrown).isNotNull();
        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(transactions, never()).save(any());
        verify(manualAudits, never()).save(any());
    }

    @Test
    void orgWideFinanceUserCanRecordPaymentForAnySection() {
        stubCommon();
        stubAccess("PAYMENT_RECORD", new ResourceAccess(true, Set.of()),
                new ResourceAccess(true, Set.of()));

        var response = service.record(request());

        assertThat(response.studentProfileId()).isEqualTo(studentId);
        verify(transactions).save(any(Transaction.class));
        verify(manualAudits).save(any());
    }

    @Test
    void studentGrantAlsoAllowsRecordingForOtherSectionsStudent() {
        stubCommon();
        stubAccess("PAYMENT_RECORD", new ResourceAccess(false, Set.of(allowedSectionId)),
                new ResourceAccess(false, Set.of(studentId)));

        var response = service.record(request());

        assertThat(response.studentProfileId()).isEqualTo(studentId);
        verify(transactions).save(any(Transaction.class));
    }

    @Test
    void scopedReportOnlyCountsTransactionsForAllowedStudent() {
        stubCommon();
        StudentProfile allowed = StudentProfile.builder().id(allowedStudentId).organization(organization)
                .branch(campus).currentClassSection(ClassSection.builder().id(allowedSectionId).build())
                .admissionNumber("AD-2").build();
        when(transactions.findOrganizationWideTransactionsLog()).thenReturn(List.of(
                transaction(student, new BigDecimal("999.00")),
                transaction(allowed, new BigDecimal("50.00"))));
        when(adjustments.findByOrganizationIdAndBranchId(orgId, branchId)).thenReturn(List.of());
        stubAccess("FINANCIAL_REPORT_VIEW", new ResourceAccess(false, Set.of()),
                new ResourceAccess(false, Set.of(allowedStudentId)));

        var report = service.report();

        assertThat(report.transactionCount()).isEqualTo(1);
        assertThat(report.successfulAmount()).isEqualByComparingTo("50.00");
    }

    @Test
    void orgWideReportStillCountsAllBranchTransactions() {
        stubCommon();
        when(transactions.findOrganizationWideTransactionsLog()).thenReturn(List.of(
                transaction(student, new BigDecimal("100.00")),
                transaction(student, new BigDecimal("25.00"))));
        when(adjustments.findByOrganizationIdAndBranchId(orgId, branchId)).thenReturn(List.of());
        stubAccess("FINANCIAL_REPORT_VIEW", new ResourceAccess(true, Set.of()),
                new ResourceAccess(true, Set.of()));

        var report = service.report();

        assertThat(report.transactionCount()).isEqualTo(2);
        assertThat(report.successfulAmount()).isEqualByComparingTo("125.00");
    }
}
