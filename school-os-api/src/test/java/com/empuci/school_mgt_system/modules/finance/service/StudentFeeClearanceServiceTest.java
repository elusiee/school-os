package com.empuci.school_mgt_system.modules.finance.service;

import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.finance.dto.response.PaymentInstructionsResponse;
import com.empuci.school_mgt_system.modules.finance.dto.response.StudentFeeClearanceResponse;
import com.empuci.school_mgt_system.modules.finance.entity.FeeStructure;
import com.empuci.school_mgt_system.modules.finance.entity.StudentBill;
import com.empuci.school_mgt_system.modules.finance.repository.StudentBillRepository;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardFeePolicyResponse;
import com.empuci.school_mgt_system.modules.grading.service.ReportCardFeePolicyService;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StudentFeeClearanceServiceTest {

    private static final UUID ORG_ID = UUID.randomUUID();
    private static final UUID STUDENT_A_ID = UUID.randomUUID();
    private static final UUID STUDENT_B_ID = UUID.randomUUID();

    @Mock private StudentBillRepository billRepository;
    @Mock private ReportCardFeePolicyService policyService;
    @Mock private SchoolPaymentSettingsService paymentSettingsService;

    private StudentFeeClearanceService service;
    private Organization org;
    private StudentProfile studentA;
    private StudentProfile studentB;
    private AcademicSession currentSession;
    private AcademicSession priorSession;
    private Term currentTerm;
    private Term priorTerm;

    @BeforeEach
    void setUp() {
        service = new StudentFeeClearanceService(billRepository, policyService, paymentSettingsService);
        org = Organization.builder().id(ORG_ID).name("Greenfield Academy").build();
        studentA = StudentProfile.builder().id(STUDENT_A_ID).organization(org).firstName("Ada").lastName("Obi").admissionNumber("GFA/001").build();
        studentB = StudentProfile.builder().id(STUDENT_B_ID).organization(org).firstName("Bola").lastName("Ade").admissionNumber("GFA/002").build();
        currentSession = AcademicSession.builder().id(UUID.randomUUID()).name("2026/2027").build();
        priorSession = AcademicSession.builder().id(UUID.randomUUID()).name("2025/2026").build();
        currentTerm = Term.builder().id(UUID.randomUUID()).name("Second Term").academicSession(currentSession).build();
        priorTerm = Term.builder().id(UUID.randomUUID()).name("Third Term").academicSession(priorSession).build();

        when(paymentSettingsService.instructions(ORG_ID))
                .thenReturn(new PaymentInstructionsResponse(true, null, null, null, null, null, true));
    }

    private StudentBill bill(StudentProfile student, String name, String category, Term term,
                             String total, String paid, String balance, String status) {
        FeeStructure fee = FeeStructure.builder()
                .id(UUID.randomUUID())
                .organization(org)
                .academicSession(term.getAcademicSession())
                .term(term)
                .name(name)
                .feeCategory(category)
                .amount(new BigDecimal(total))
                .build();
        return StudentBill.builder()
                .id(UUID.randomUUID())
                .studentProfile(student)
                .feeStructure(fee)
                .totalAmount(new BigDecimal(total))
                .amountPaid(new BigDecimal(paid))
                .balanceDue(new BigDecimal(balance))
                .status(status)
                .build();
    }

    private void stubPolicy(boolean allowPartPaid, boolean allowOwingSchool, boolean allowOwingOther) {
        when(policyService.getPolicy(ORG_ID)).thenReturn(new ReportCardFeePolicyResponse(
                ORG_ID, allowPartPaid, allowOwingSchool, allowOwingOther, true, null));
    }

    @Test
    void fullyPaidAndWaivedOrCancelledBillsAreAllowed() {
        stubPolicy(false, false, false);
        when(billRepository.findByStudentProfileId(STUDENT_A_ID)).thenReturn(List.of(
                bill(studentA, "Tuition", "SCHOOL_FEES", currentTerm, "100000", "100000", "0", "PAID"),
                bill(studentA, "Cancelled Levy", "OTHER_FEES", currentTerm, "5000", "0", "5000", "CANCELLED"),
                bill(studentA, "Scholarship Waiver", "SCHOOL_FEES", currentTerm, "25000", "0", "25000", "WAIVED")
        ));

        StudentFeeClearanceResponse res = service.evaluate(studentA, currentTerm);
        assertTrue(res.canViewReportCard());
        assertEquals("ALLOWED", res.accessStatus());
        assertEquals("PAID", res.paymentStatus());
        assertEquals(BigDecimal.ZERO, res.outstandingBalance());
        assertTrue(res.blockingObligations().isEmpty());
    }

    @Test
    void partPaymentAllowedWhileZeroPaymentBlockedWorksIndependently() {
        stubPolicy(true, false, true);
        // Student A paid partially on current school fees -> ALLOWED
        when(billRepository.findByStudentProfileId(STUDENT_A_ID)).thenReturn(List.of(
                bill(studentA, "Tuition", "SCHOOL_FEES", currentTerm, "100000", "40000", "60000", "PARTIALLY_PAID")
        ));
        // Student B paid nothing on school fees (only old term paid) -> RESTRICTED
        when(billRepository.findByStudentProfileId(STUDENT_B_ID)).thenReturn(List.of(
                bill(studentB, "Old Tuition", "SCHOOL_FEES", priorTerm, "90000", "90000", "0", "PAID"),
                bill(studentB, "Current Tuition", "SCHOOL_FEES", currentTerm, "100000", "0", "100000", "PENDING")
        ));

        StudentFeeClearanceResponse a = service.evaluate(studentA, currentTerm);
        assertTrue(a.canViewReportCard());

        StudentFeeClearanceResponse b = service.evaluate(studentB, currentTerm);
        assertFalse(b.canViewReportCard());
        assertEquals("RESTRICTED", b.accessStatus());
        assertEquals("UNPAID", b.paymentStatus());
        assertEquals(new BigDecimal("100000"), b.outstandingBalance());
        assertEquals(1, b.blockingObligations().size());
        assertEquals("Current Tuition", b.blockingObligations().getFirst().feeName());
    }

    @Test
    void partPaymentDisabledRestrictsEvenWhenOwingSchoolFeesIsEnabled() {
        stubPolicy(false, true, true);
        when(billRepository.findByStudentProfileId(STUDENT_A_ID)).thenReturn(List.of(
                bill(studentA, "Tuition", "SCHOOL_FEES", currentTerm, "100000", "30000", "70000", "PARTIALLY_PAID")
        ));

        StudentFeeClearanceResponse res = service.evaluate(studentA, currentTerm);
        assertFalse(res.canViewReportCard());
        assertEquals("PARTIALLY_PAID", res.paymentStatus());
        assertTrue(res.applicableFeeCategories().contains("SCHOOL_FEES"));
    }

    @Test
    void otherFeesRestrictionBlocksIndependentlyWhenSchoolFeesAreCleared() {
        stubPolicy(true, true, false);
        when(billRepository.findByStudentProfileId(STUDENT_A_ID)).thenReturn(List.of(
                bill(studentA, "Tuition", "SCHOOL_FEES", currentTerm, "100000", "100000", "0", "PAID"),
                bill(studentA, "Bus Fee", "OTHER_FEES", currentTerm, "15000", "0", "15000", "PENDING")
        ));

        StudentFeeClearanceResponse res = service.evaluate(studentA, currentTerm);
        assertFalse(res.canViewReportCard());
        assertEquals(List.of("OTHER_FEES"), res.applicableFeeCategories());
        assertEquals(new BigDecimal("15000"), res.outstandingBalance());
        assertTrue(res.paymentActionAvailable());
    }

    @Test
    void unpaidBillFromPreviousSessionStillRestrictsAcrossSessions() {
        stubPolicy(true, false, true);
        when(billRepository.findByStudentProfileId(STUDENT_A_ID)).thenReturn(List.of(
                bill(studentA, "Arrears Tuition 2025/2026", "SCHOOL_FEES", priorTerm, "50000", "0", "50000", "PENDING")
        ));

        StudentFeeClearanceResponse res = service.evaluate(studentA, currentTerm);
        assertFalse(res.canViewReportCard());
        assertEquals("2025/2026", res.blockingObligations().getFirst().academicSessionName());
        assertEquals(new BigDecimal("50000"), res.outstandingBalance());
    }

    @Test
    void onlyRestrictingCategoryAppearsInBlockingObligationsWhenOtherFeesArePermitted() {
        stubPolicy(false, false, true);
        when(billRepository.findByStudentProfileId(STUDENT_A_ID)).thenReturn(List.of(
                bill(studentA, "Tuition", "SCHOOL_FEES", currentTerm, "100000", "0", "100000", "PENDING"),
                bill(studentA, "Sports Kit", "OTHER_FEES", currentTerm, "8000", "0", "8000", "PENDING")
        ));

        StudentFeeClearanceResponse res = service.evaluate(studentA, currentTerm);
        assertFalse(res.canViewReportCard());
        assertEquals(List.of("SCHOOL_FEES"), res.applicableFeeCategories());
        assertEquals(1, res.blockingObligations().size());
        assertEquals("Tuition", res.blockingObligations().getFirst().feeName());
        assertEquals(new BigDecimal("100000"), res.outstandingBalance());
    }
}
