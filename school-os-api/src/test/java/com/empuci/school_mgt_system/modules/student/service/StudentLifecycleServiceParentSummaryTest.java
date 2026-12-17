package com.empuci.school_mgt_system.modules.student.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceRecord;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.AttendanceRecordRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.finance.dto.response.StudentFeeClearanceResponse;
import com.empuci.school_mgt_system.modules.finance.entity.FeeStructure;
import com.empuci.school_mgt_system.modules.finance.entity.StudentBill;
import com.empuci.school_mgt_system.modules.finance.repository.FeeStructureRepository;
import com.empuci.school_mgt_system.modules.finance.repository.StudentBillRepository;
import com.empuci.school_mgt_system.modules.finance.service.StudentFeeClearanceService;
import com.empuci.school_mgt_system.modules.forms.service.CustomFieldService;
import com.empuci.school_mgt_system.modules.grading.entity.GradeScale;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.entity.TermResultStatus;
import com.empuci.school_mgt_system.modules.grading.repository.GradeScaleRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.dto.response.LinkedChildResponse;
import com.empuci.school_mgt_system.modules.student.dto.response.ParentChildSummaryResponse;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentRelationship;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentEnrollmentHistoryRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Parent dashboard summaries must be relationship-scoped, cross-branch and publish-aware. */
class StudentLifecycleServiceParentSummaryTest {

    private final UUID organizationId = UUID.randomUUID();
    private final UUID parentId = UUID.randomUUID();
    private final UUID childAId = UUID.randomUUID();
    private final UUID childBId = UUID.randomUUID();
    private final UUID unlinkedId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID termId = UUID.randomUUID();

    private final StudentProfileRepository studentRepository = mock(StudentProfileRepository.class);
    private final StudentEnrollmentHistoryRepository historyRepository = mock(StudentEnrollmentHistoryRepository.class);
    private final ParentStudentMappingRepository parentMappingRepository = mock(ParentStudentMappingRepository.class);
    private final ClassSectionRepository classSectionRepository = mock(ClassSectionRepository.class);
    private final FeeStructureRepository feeStructureRepository = mock(FeeStructureRepository.class);
    private final StudentBillRepository billRepository = mock(StudentBillRepository.class);
    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final BranchRepository branchRepository = mock(BranchRepository.class);
    private final AcademicSessionRepository academicSessionRepository = mock(AcademicSessionRepository.class);
    private final InternalNotificationRepository internalNotificationRepository = mock(InternalNotificationRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final ClassesRepository classesRepository = mock(ClassesRepository.class);
    private final SecurityContextHelper securityHelper = mock(SecurityContextHelper.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final ParentPortalAccessService parentPortalAccess = mock(ParentPortalAccessService.class);
    private final AttendanceRecordRepository attendanceRepository = mock(AttendanceRecordRepository.class);
    private final TermResultRepository termResultRepository = mock(TermResultRepository.class);
    private final TermRepository termRepository = mock(TermRepository.class);
    private final GradeScaleRepository gradeScaleRepository = mock(GradeScaleRepository.class);
    private final CustomFieldService customFieldService = mock(CustomFieldService.class);
    private final PortalUrlBuilder portalUrlBuilder = mock(PortalUrlBuilder.class);
    private final PlanEntitlementService planEntitlementService = mock(PlanEntitlementService.class);
    private final StudentFeeClearanceService feeClearanceService = mock(StudentFeeClearanceService.class);

    private StudentLifecycleService service;
    private AcademicSession session;
    private Term term;

    @BeforeEach
    void setUp() {
        service = new StudentLifecycleService(
                studentRepository,
                historyRepository,
                parentMappingRepository,
                classSectionRepository,
                feeStructureRepository,
                billRepository,
                organizationRepository,
                branchRepository,
                new com.empuci.school_mgt_system.modules.student.service.AdmissionNumberFormat(),
                academicSessionRepository,
                internalNotificationRepository,
                userRepository,
                notificationService,
                classesRepository,
                securityHelper,
                authorizationService,
                parentPortalAccess,
                attendanceRepository,
                termResultRepository,
                termRepository,
                gradeScaleRepository,
                customFieldService,
                portalUrlBuilder,
                planEntitlementService,
                mock(com.empuci.school_mgt_system.modules.media.service.AssetService.class),
                mock(com.empuci.school_mgt_system.modules.audit.service.AuditService.class)
        );

        TenantContext.setOrganizationId(organizationId);
        session = AcademicSession.builder()
                .id(sessionId)
                .name("2026/2027")
                .startDate(LocalDate.of(2026, 9, 1))
                .endDate(LocalDate.of(2027, 7, 31))
                .isCurrent(true)
                .build();
        term = Term.builder()
                .id(termId)
                .name("First term")
                .status(TermStatus.ACTIVE)
                .startDate(LocalDate.of(2026, 9, 1))
                .endDate(LocalDate.of(2026, 12, 18))
                .sequence(1)
                .academicSession(session)
                .build();
        when(academicSessionRepository.findByOrganizationIdAndIsCurrentTrue(organizationId))
                .thenReturn(Optional.of(session));
        when(termRepository.findByAcademicSessionIdAndStatus(sessionId, TermStatus.ACTIVE))
                .thenReturn(Optional.of(term));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void loadsOnlyLinkedChildrenAcrossBranchesWithScopedEnrichment() {
        User parent = User.builder().id(parentId).firstName("Ngozi").lastName("Parent").build();
        Branch main = Branch.builder().id(UUID.randomUUID()).name("Main campus").build();
        Branch north = Branch.builder().id(UUID.randomUUID()).name("North campus").build();
        User teacher = User.builder().id(UUID.randomUUID()).firstName("Amara").lastName("Okafor")
                .phone("+15550001").build();
        ClassSection sectionA = ClassSection.builder().id(UUID.randomUUID()).name("JSS 1 A")
                .classTeacher(teacher).build();
        ClassSection sectionB = ClassSection.builder().id(UUID.randomUUID()).name("JSS 2 B").build();
        StudentProfile childA = student(childAId, "Ada", "Parent", "AD-001", main, sectionA);
        StudentProfile childB = student(childBId, "Chidi", "Parent", "AD-002", north, sectionB);
        StudentProfile unlinked = student(unlinkedId, "Foreign", "Child", "AD-999", main, sectionA);

        when(parentMappingRepository.findByParentAndOrganization(parentId, organizationId))
                .thenReturn(List.of(
                        link(parent, childA, ParentStudentRelationship.MOTHER, true),
                        link(parent, childB, ParentStudentRelationship.FATHER, false)));
        when(studentRepository.findById(childAId)).thenReturn(Optional.of(childA));
        when(studentRepository.findById(childBId)).thenReturn(Optional.of(childB));
        when(attendanceRepository.findByStudentProfileIdAndDateBetween(
                eq(childAId), eq(term.getStartDate()), eq(term.getEndDate())))
                .thenReturn(List.of(
                        attendance(AttendanceStatus.PRESENT),
                        attendance(AttendanceStatus.PRESENT),
                        attendance(AttendanceStatus.LATE),
                        attendance(AttendanceStatus.ABSENT),
                        attendance(AttendanceStatus.EXCUSED)));
        when(attendanceRepository.findByStudentProfileIdAndDateBetween(
                eq(childBId), eq(term.getStartDate()), eq(term.getEndDate())))
                .thenReturn(List.of(attendance(AttendanceStatus.ABSENT)));

        FeeStructure feeStructure = FeeStructure.builder().id(UUID.randomUUID()).academicSession(session).build();
        when(billRepository.findByStudentProfileId(childAId)).thenReturn(List.of(
                bill(new BigDecimal("1000.00"), new BigDecimal("600.00"), new BigDecimal("400.00"), feeStructure)));
        when(billRepository.findByStudentProfileId(childBId)).thenReturn(List.of(
                bill(new BigDecimal("500.00"), BigDecimal.ZERO, new BigDecimal("500.00"), feeStructure)));

        TermResult published = TermResult.builder()
                .id(UUID.randomUUID())
                .studentProfile(childA)
                .term(term)
                .status(TermResultStatus.FINALIZED)
                .position(1)
                .totalScore(new BigDecimal("320.00"))
                .averageScore(new BigDecimal("80.00"))
                .teacherRemark("Excellent work")
                .generatedAt(Instant.parse("2026-11-01T10:00:00Z"))
                .build();
        when(termResultRepository.findPublishedForStudents(
                eq(List.of(childAId, childBId)), eq(organizationId), eq(TermResultStatus.FINALIZED)))
                .thenReturn(List.of(published));
        when(gradeScaleRepository.findMatchingGrade(organizationId, new BigDecimal("80.00")))
                .thenReturn(Optional.of(GradeScale.builder().gradeLabel("A").build()));

        List<ParentChildSummaryResponse> rows = service.loadChildrenSummaryForParentDashboard(parentId);

        assertEquals(2, rows.size());
        ParentChildSummaryResponse a = rows.stream().filter(r -> childAId.equals(r.studentProfileId())).findFirst().orElseThrow();
        ParentChildSummaryResponse b = rows.stream().filter(r -> childBId.equals(r.studentProfileId())).findFirst().orElseThrow();

        assertEquals("Main campus", a.branchName());
        assertEquals("JSS 1 A", a.classSectionName());
        assertEquals("Amara Okafor", a.classTeacherName());
        assertEquals("+15550001", a.classTeacherPhone());
        assertEquals("MOTHER", a.relationship());
        assertEquals(Boolean.TRUE, a.isPrimaryContact());
        assertEquals("FINALIZED", a.reportStatus());
        assertEquals("First term", a.reportTermName());
        assertEquals("2026/2027", a.reportSessionName());
        assertEquals(1, a.reportPosition());
        assertEquals(0, new BigDecimal("80.00").compareTo(a.reportAverageScore()));
        assertEquals("A", a.reportGradeLabel());
        assertEquals("Excellent work", a.reportTeacherRemark());
        assertEquals(2, a.presentCount());
        assertEquals(1, a.absentCount());
        assertEquals(1, a.lateCount());
        assertEquals(1, a.excusedCount());
        assertEquals(0, new BigDecimal("60.00").compareTo(a.attendanceRatePercentage()));
        assertEquals("PARTIALLY_PAID", a.feeStatus());
        assertEquals("First term", a.feeTermName());
        assertEquals(1, a.feeBillCount());
        assertEquals(0, new BigDecimal("1000.00").compareTo(a.feeTotalAmount()));
        assertEquals(0, new BigDecimal("600.00").compareTo(a.feeAmountPaid()));
        assertEquals(0, new BigDecimal("400.00").compareTo(a.feeBalanceDue()));

        assertEquals("North campus", b.branchName());
        assertNull(b.classTeacherName());
        assertNull(b.classTeacherPhone());
        assertEquals("FATHER", b.relationship());
        assertEquals(Boolean.FALSE, b.isPrimaryContact());
        assertNull(b.reportStatus());
        assertNull(b.reportPosition());
        assertEquals(0, b.presentCount());
        assertEquals(1, b.absentCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(b.attendanceRatePercentage()));
        assertEquals("UNPAID", b.feeStatus());

        verify(parentPortalAccess).requireChildAccess(parentId, organizationId, childAId);
        verify(parentPortalAccess).requireChildAccess(parentId, organizationId, childBId);
        verify(termResultRepository).findPublishedForStudents(
                eq(List.of(childAId, childBId)), eq(organizationId), eq(TermResultStatus.FINALIZED));
        verify(studentRepository, never()).findById(unlinkedId);
        assertTrue(rows.stream().noneMatch(row -> unlinkedId.equals(row.studentProfileId())));
    }

    @Test
    void neverExposesAPositionUnlessTheResultQueryAskedForFinalizedReports() {
        User parent = User.builder().id(parentId).build();
        Branch branch = Branch.builder().id(UUID.randomUUID()).name("Main campus").build();
        StudentProfile child = student(childAId, "Ada", "Parent", "AD-001", branch, null);
        when(parentMappingRepository.findByParentAndOrganization(parentId, organizationId))
                .thenReturn(List.of(link(parent, child, ParentStudentRelationship.GUARDIAN, true)));
        when(studentRepository.findById(childAId)).thenReturn(Optional.of(child));
        when(attendanceRepository.findByStudentProfileIdAndDateBetween(
                eq(childAId), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());
        when(billRepository.findByStudentProfileId(childAId)).thenReturn(List.of());
        when(termResultRepository.findPublishedForStudents(
                eq(List.of(childAId)), eq(organizationId), eq(TermResultStatus.FINALIZED)))
                .thenReturn(List.of());

        List<ParentChildSummaryResponse> rows = service.loadChildrenSummaryForParentDashboard(parentId);

        assertEquals(1, rows.size());
        assertNull(rows.get(0).reportStatus());
        assertNull(rows.get(0).reportPosition());
        assertNull(rows.get(0).reportAverageScore());
        assertNull(rows.get(0).attendanceRatePercentage());
        assertEquals("NONE", rows.get(0).feeStatus());
        verify(termResultRepository).findPublishedForStudents(
                eq(List.of(childAId)), eq(organizationId), eq(TermResultStatus.FINALIZED));
    }

    @Test
    void publishedReportMetricsAreRedactedWhenFeeClearanceRestrictsChild() {
        service.setFeeClearanceService(feeClearanceService);
        User parent = User.builder().id(parentId).firstName("Ngozi").lastName("Parent").build();
        Branch branchA = Branch.builder().id(UUID.randomUUID()).name("Main campus").build();
        ClassSection sectionA = ClassSection.builder().id(UUID.randomUUID()).name("JSS 1 A").build();
        StudentProfile childA = student(childAId, "Ada", "Okafor", "ADM-01", branchA, sectionA);
        TermResult publishedA = TermResult.builder()
                .id(UUID.randomUUID())
                .studentProfile(childA)
                .term(term)
                .status(TermResultStatus.FINALIZED)
                .position(1)
                .totalScore(new BigDecimal("540"))
                .averageScore(new BigDecimal("90"))
                .teacherRemark("Excellent result")
                .generatedAt(Instant.now())
                .build();

        when(parentMappingRepository.findByParentAndOrganization(parentId, organizationId))
                .thenReturn(List.of(link(parent, childA, ParentStudentRelationship.MOTHER, true)));
        when(studentRepository.findById(childAId)).thenReturn(Optional.of(childA));
        when(termResultRepository.findPublishedForStudents(
                eq(List.of(childAId)), eq(organizationId), eq(TermResultStatus.FINALIZED)))
                .thenReturn(List.of(publishedA));
        when(feeClearanceService.evaluate(childA, term)).thenReturn(new StudentFeeClearanceResponse(
                false, "RESTRICTED", "Unpaid tuition fees",
                childAId, "Ada Okafor", "ADM-01", sessionId, "2026/2027", termId, "First Term",
                "UNPAID", new BigDecimal("50000"), BigDecimal.ZERO, new BigDecimal("50000"),
                List.of("SCHOOL_FEES"), List.of(), List.of(), true));

        List<ParentChildSummaryResponse> rows = service.loadChildrenSummaryForParentDashboard(parentId);
        assertEquals(1, rows.size());
        ParentChildSummaryResponse row = rows.getFirst();
        assertTrue(row.reportAccessRestricted());
        assertEquals("Unpaid tuition fees", row.reportRestrictionReason());
        assertNull(row.reportPosition());
        assertNull(row.reportTotalScore());
        assertNull(row.reportAverageScore());
        assertNull(row.reportGradeLabel());
        assertNull(row.reportTeacherRemark());
    }

    @Test
    void hasChildrenLinked_hidesChildrenOutsideResourceScopeAndActiveBranch() {
        UUID branchId = UUID.randomUUID();
        UUID otherBranchId = UUID.randomUUID();
        UUID allowedSectionId = UUID.randomUUID();
        UUID hiddenSectionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Branch branch = Branch.builder().id(branchId).name("Main campus").build();
        Branch otherBranch = Branch.builder().id(otherBranchId).name("North campus").build();
        ClassSection allowedSection = ClassSection.builder().id(allowedSectionId).name("A").build();
        ClassSection hiddenSection = ClassSection.builder().id(hiddenSectionId).name("B").build();
        User parent = User.builder().id(parentId).build();
        StudentProfile hiddenStudent = student(
                childAId, "Ada", "Okafor", "ADM-01", branch, hiddenSection);
        StudentProfile otherBranchStudent = student(
                childBId, "Tomi", "Adebayo", "ADM-02", otherBranch, allowedSection);
        BranchContext.setBranchId(branchId);
        when(userRepository.existsByIdAndOrganizationId(parentId, organizationId)).thenReturn(true);
        when(parentMappingRepository.findByParentAndOrganization(parentId, organizationId))
                .thenReturn(List.of(
                        link(parent, hiddenStudent, ParentStudentRelationship.GUARDIAN, false),
                        link(parent, otherBranchStudent, ParentStudentRelationship.GUARDIAN, false)));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(actorId);
        when(authorizationService.getAccessibleResourceIds(
                actorId, organizationId, branchId, "PARENT_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(false, Set.of(allowedSectionId)));
        when(authorizationService.getAccessibleResourceIds(
                actorId, organizationId, branchId, "PARENT_VIEW", ResourceType.STUDENT))
                .thenReturn(new ResourceAccess(false, Set.of()));

        assertFalse(service.hasChildrenLinked(parentId));

        verify(parentMappingRepository).findByParentAndOrganization(parentId, organizationId);
        verify(parentMappingRepository, never()).existsByParentAndOrganization(any(), any());
        verify(authorizationService, never()).getAccessibleResourceIds(
                actorId, organizationId, otherBranchId, "PARENT_VIEW", ResourceType.CLASS_SECTION);
    }

    @Test
    void hasChildrenLinked_returnsTrueForAVisibleChild() {
        UUID branchId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Branch branch = Branch.builder().id(branchId).name("Main campus").build();
        ClassSection section = ClassSection.builder().id(sectionId).name("A").build();
        User parent = User.builder().id(parentId).build();
        StudentProfile visibleStudent = student(
                childAId, "Ada", "Okafor", "ADM-01", branch, section);
        BranchContext.setBranchId(branchId);
        when(userRepository.existsByIdAndOrganizationId(parentId, organizationId)).thenReturn(true);
        when(parentMappingRepository.findByParentAndOrganization(parentId, organizationId))
                .thenReturn(List.of(link(parent, visibleStudent, ParentStudentRelationship.GUARDIAN, false)));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(actorId);
        when(authorizationService.getAccessibleResourceIds(
                actorId, organizationId, branchId, "PARENT_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(false, Set.of(sectionId)));
        when(authorizationService.getAccessibleResourceIds(
                actorId, organizationId, branchId, "PARENT_VIEW", ResourceType.STUDENT))
                .thenReturn(new ResourceAccess(false, Set.of()));

        assertTrue(service.hasChildrenLinked(parentId));
    }

    @Test
    void listLinkedChildrenFiltersStudentsOutsideParentViewResourceScope() {
        UUID branchId = UUID.randomUUID();
        UUID allowedSectionId = UUID.randomUUID();
        UUID hiddenSectionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Branch branch = Branch.builder().id(branchId).name("Main campus").build();
        ClassSection allowedSection = ClassSection.builder().id(allowedSectionId).name("A").build();
        ClassSection hiddenSection = ClassSection.builder().id(hiddenSectionId).name("B").build();
        User parent = User.builder().id(parentId).build();
        StudentProfile allowedStudent = student(
                childAId, "Ada", "Okafor", "ADM-01", branch, allowedSection);
        StudentProfile hiddenStudent = student(
                childBId, "Tomi", "Adebayo", "ADM-02", branch, hiddenSection);
        BranchContext.setBranchId(branchId);
        when(userRepository.existsByIdAndOrganizationId(parentId, organizationId)).thenReturn(true);
        when(parentMappingRepository.findByParentAndOrganization(parentId, organizationId))
                .thenReturn(List.of(
                        link(parent, allowedStudent, ParentStudentRelationship.GUARDIAN, false),
                        link(parent, hiddenStudent, ParentStudentRelationship.GUARDIAN, false)));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(actorId);
        when(authorizationService.getAccessibleResourceIds(
                actorId, organizationId, branchId, "PARENT_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(false, Set.of(allowedSectionId)));
        when(authorizationService.getAccessibleResourceIds(
                actorId, organizationId, branchId, "PARENT_VIEW", ResourceType.STUDENT))
                .thenReturn(new ResourceAccess(false, Set.of()));

        List<LinkedChildResponse> rows = service.listLinkedChildren(parentId);

        assertEquals(1, rows.size());
        assertEquals(childAId, rows.getFirst().studentProfileId());
    }

    private StudentProfile student(UUID id, String firstName, String lastName, String admissionNumber,
                                   Branch branch, ClassSection section) {
        return StudentProfile.builder()
                .id(id)
                .firstName(firstName)
                .lastName(lastName)
                .admissionNumber(admissionNumber)
                .branch(branch)
                .currentClassSection(section)
                .build();
    }

    private ParentStudentMapping link(User parent, StudentProfile child,
                                      ParentStudentRelationship relationship, boolean primary) {
        return ParentStudentMapping.builder()
                .id(UUID.randomUUID())
                .parent(parent)
                .studentProfile(child)
                .relationship(relationship)
                .isPrimaryContact(primary)
                .build();
    }

    private AttendanceRecord attendance(AttendanceStatus status) {
        return AttendanceRecord.builder().id(UUID.randomUUID()).date(term.getStartDate()).status(status).build();
    }

    private StudentBill bill(BigDecimal total, BigDecimal paid, BigDecimal balance, FeeStructure feeStructure) {
        return StudentBill.builder()
                .id(UUID.randomUUID())
                .totalAmount(total)
                .amountPaid(paid)
                .balanceDue(balance)
                .status("PENDING")
                .feeStructure(feeStructure)
                .build();
    }
}
