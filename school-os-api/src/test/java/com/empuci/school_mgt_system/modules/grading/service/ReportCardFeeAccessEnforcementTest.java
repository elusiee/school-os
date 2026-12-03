package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.exception.ReportCardFeeRestrictedException;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.AttendanceRecordRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.finance.dto.response.StudentFeeClearanceResponse;
import com.empuci.school_mgt_system.modules.finance.service.StudentFeeClearanceService;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardResponse;
import com.empuci.school_mgt_system.modules.grading.entity.*;
import com.empuci.school_mgt_system.modules.grading.repository.*;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ReportCardFeeAccessEnforcementTest {

    private static final UUID ORG_ID = UUID.randomUUID();
    private static final UUID BRANCH_ID = UUID.randomUUID();
    private static final UUID STUDENT_ID = UUID.randomUUID();
    private static final UUID TERM_ID = UUID.randomUUID();
    private static final UUID SECTION_ID = UUID.randomUUID();
    private static final UUID PARENT_ID = UUID.randomUUID();
    private static final UUID STAFF_ID = UUID.randomUUID();

    @Mock private TermResultRepository termResultRepository;
    @Mock private StudentScoreRepository scoreRepository;
    @Mock private AssessmentConfigRepository configRepository;
    @Mock private GradeScaleRepository gradeScaleRepository;
    @Mock private StudentProfileRepository studentRepository;
    @Mock private AttendanceRecordRepository attendanceRepository;
    @Mock private TermRepository termRepository;
    @Mock private AcademicSessionRepository academicSessionRepository;
    @Mock private ClassSectionRepository classSectionRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private InternalNotificationRepository internalNotificationRepository;
    @Mock private NotificationService notificationService;
    @Mock private ParentStudentMappingRepository parentStudentMappingRepository;
    @Mock private UserRepository userRepository;
    @Mock private ResultOverrideLogRepository resultOverrideLogRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private SecurityContextHelper securityHelper;
    @Mock private AuditService audit;
    @Mock private PortalUrlBuilder portalUrlBuilder;
    @Mock private PlanEntitlementService planEntitlementService;
    @Mock private ReportCardSignatoryService signatoryService;
    @Mock private StudentFeeClearanceService feeClearanceService;

    private ReportCardService reportCardService;
    private ParentReportCardFeeGuard feeGuard;
    private Organization org;
    private Branch branch;
    private StudentProfile student;
    private Term term;
    private TermResult result;

    @BeforeEach
    void setUp() {
        reportCardService = new ReportCardService(
                termResultRepository, scoreRepository, configRepository, gradeScaleRepository,
                studentRepository, attendanceRepository, termRepository, academicSessionRepository,
                classSectionRepository, organizationRepository, internalNotificationRepository,
                notificationService, parentStudentMappingRepository, userRepository,
                resultOverrideLogRepository, authorizationService, securityHelper, audit,
                portalUrlBuilder, planEntitlementService, signatoryService);
        reportCardService.setFeeClearanceService(feeClearanceService);

        feeGuard = new ParentReportCardFeeGuard(
                feeClearanceService, studentRepository, termRepository, termResultRepository,
                parentStudentMappingRepository, authorizationService, securityHelper);

        org = Organization.builder().id(ORG_ID).name("Greenfield Academy").build();
        branch = Branch.builder().id(BRANCH_ID).organization(org).name("Main").build();
        AcademicSession session = AcademicSession.builder().id(UUID.randomUUID()).name("2026/2027").build();
        term = Term.builder().id(TERM_ID).name("First Term").academicSession(session)
                .startDate(LocalDate.of(2026, 9, 1)).endDate(LocalDate.of(2026, 12, 1)).build();
        ClassSection section = ClassSection.builder().id(SECTION_ID).organization(org).branch(branch)
                .classes(Classes.builder().id(UUID.randomUUID()).name("JSS 1").build()).name("JSS 1A").build();
        student = StudentProfile.builder().id(STUDENT_ID).organization(org).branch(branch)
                .currentClassSection(section).firstName("Chioma").lastName("Okoro").admissionNumber("GFA/002").build();
        result = TermResult.builder().id(UUID.randomUUID()).studentProfile(student).term(term)
                .classSection(section).status(TermResultStatus.FINALIZED).totalScore(new BigDecimal("90"))
                .averageScore(new BigDecimal("90")).position(1).generatedAt(Instant.now()).build();

        TenantContext.setOrganizationId(ORG_ID);
        BranchContext.setBranchId(BRANCH_ID);
        when(studentRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));
        when(studentRepository.findByIdInActiveBranch(STUDENT_ID)).thenReturn(Optional.of(student));
        when(termRepository.findByIdAndOrganizationId(TERM_ID, ORG_ID)).thenReturn(Optional.of(term));
        when(termResultRepository.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID)).thenReturn(Optional.of(result));
        when(organizationRepository.findById(ORG_ID)).thenReturn(Optional.of(org));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void restrictedParentIsBlockedWithoutExposingAcademicScores() {
        when(securityHelper.getAuthenticatedUserId()).thenReturn(PARENT_ID);
        when(securityHelper.hasAuthority("PARENT_PORTAL_VIEW")).thenReturn(true);
        when(parentStudentMappingRepository.findByParentStudentAndOrganization(PARENT_ID, STUDENT_ID, ORG_ID))
                .thenReturn(Optional.of(ParentStudentMapping.builder().id(UUID.randomUUID()).build()));

        StudentFeeClearanceResponse decision = new StudentFeeClearanceResponse(
                false, "RESTRICTED", "Restricted due to unpaid tuition",
                STUDENT_ID, "Chioma Okoro", "GFA/002", term.getAcademicSession().getId(), "2026/2027",
                TERM_ID, "First Term", "UNPAID", new BigDecimal("100000"), BigDecimal.ZERO,
                new BigDecimal("100000"), List.of("SCHOOL_FEES"), List.of(), List.of(), true);
        doThrow(new ReportCardFeeRestrictedException(decision))
                .when(feeClearanceService).assertParentCanViewReportCard(student, term);

        ReportCardFeeRestrictedException ex = assertThrows(
                ReportCardFeeRestrictedException.class,
                () -> reportCardService.loadReportCard(STUDENT_ID, TERM_ID));

        assertFalse(ex.getDecision().canViewReportCard());
        verifyNoInteractions(scoreRepository);
    }

    @Test
    void staffAccessRemainsUnaffectedWhenParentFeePolicyRestrictsStudent() {
        when(securityHelper.getAuthenticatedUserId()).thenReturn(STAFF_ID);
        when(securityHelper.hasAuthority("PARENT_PORTAL_VIEW")).thenReturn(false);
        when(securityHelper.hasAuthority("PARENT_VIEW")).thenReturn(false);
        when(authorizationService.hasResourceAccess(
                STAFF_ID, ORG_ID, BRANCH_ID, "RESULT_VIEW", ResourceType.CLASS_SECTION, SECTION_ID))
                .thenReturn(true);

        Subject math = Subject.builder().id(UUID.randomUUID()).name("Math").code("MTH").build();
        AssessmentConfig cfg = AssessmentConfig.builder()
                .id(UUID.randomUUID()).name("Exam").weightPercentage(new BigDecimal("100"))
                .maxScore(new BigDecimal("100")).sequence(1).isLocked(true).subject(math)
                .term(term).academicSession(term.getAcademicSession()).organization(org).branch(branch).build();
        StudentScore score = StudentScore.builder()
                .id(UUID.randomUUID()).scoreEarned(new BigDecimal("90")).submitted(true)
                .studentProfile(student).classSection(result.getClassSection()).assessmentConfig(cfg).build();
        when(scoreRepository.findByStudentProfileIdAndClassSectionId(STUDENT_ID, SECTION_ID))
                .thenReturn(List.of(score));
        when(attendanceRepository.findByStudentProfileIdAndDateBetween(any(), any(), any())).thenReturn(List.of());

        ReportCardResponse response = reportCardService.loadStaffReportCard(STUDENT_ID, TERM_ID);
        assertNotNull(response);
        assertEquals("Chioma Okoro", response.studentName());
        verifyNoInteractions(feeClearanceService);
    }

    @Test
    void secondaryTraitAndCustomEndpointsEnforceParentFeeGuard() {
        when(securityHelper.getAuthenticatedUserId()).thenReturn(PARENT_ID);
        when(securityHelper.hasAuthority("PARENT_PORTAL_VIEW")).thenReturn(true);
        when(parentStudentMappingRepository.findByParentStudentAndOrganization(PARENT_ID, STUDENT_ID, ORG_ID))
                .thenReturn(Optional.of(ParentStudentMapping.builder().id(UUID.randomUUID()).build()));
        doThrow(new ReportCardFeeRestrictedException(null))
                .when(feeClearanceService).assertParentCanViewReportCard(student, term);

        assertThrows(ReportCardFeeRestrictedException.class,
                () -> feeGuard.assertParentAllowedForStudentAndTerm(STUDENT_ID, TERM_ID));
    }
}
