package com.empuci.school_mgt_system.modules.student.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.AttendanceRecordRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.finance.repository.FeeStructureRepository;
import com.empuci.school_mgt_system.modules.finance.repository.StudentBillRepository;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.grading.repository.GradeScaleRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.forms.service.CustomFieldService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.dto.request.StudentUpdateRequest;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.Gender;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentEnrollmentHistoryRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression coverage for the two student-lifecycle defects that used to be listed in FORMS-NOTES.md:
 * profile updates failing when no parent is linked, and the bulk importer accepting impossible dates.
 */
class StudentLifecycleServiceUpdateAndImportTest {

    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID sectionId = UUID.randomUUID();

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
    private final AdmissionNumberFormat admissionNumberFormat = new AdmissionNumberFormat();
    private final PortalUrlBuilder portalUrlBuilder = mock(PortalUrlBuilder.class);
    private final CustomFieldService customFieldService = mock(CustomFieldService.class);
    private final PlanEntitlementService planEntitlementService = mock(PlanEntitlementService.class);

    private StudentLifecycleService service;

    @BeforeEach
    void setUp() {
        when(organizationRepository.findByIdWithLock(any())).thenReturn(
                Optional.of(Organization.builder().id(UUID.randomUUID()).name("Test School").build()));
        service = new StudentLifecycleService(
                studentRepository,
                historyRepository,
                parentMappingRepository,
                classSectionRepository,
                feeStructureRepository,
                billRepository,
                organizationRepository,
                branchRepository,
                admissionNumberFormat,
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
        BranchContext.setBranchId(branchId);
        when(securityHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.getAccessibleResourceIds(any(), any(), any(), anyString(), any()))
                .thenReturn(new ResourceAccess(true, Set.of()));
        when(customFieldService.visibleTo(eq(FormPurpose.STUDENT_ONBOARDING), any())).thenReturn(Map.of());
        when(customFieldService.activeDefinitions(FormPurpose.STUDENT_ONBOARDING)).thenReturn(List.of());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
    }

    private Organization organization() {
        return Organization.builder()
                .id(organizationId)
                .name("Greenfield School")
                .slug("greenfield")
                .address("1 School Road")
                .email("office@greenfield.edu.ng")
                .build();
    }

    private StudentProfile student(EnrollmentStatus status) {
        return StudentProfile.builder()
                .id(studentId)
                .organization(organization())
                .branch(Branch.builder().id(branchId).name("Main Campus").build())
                .admissionNumber("SCH-2026-0001")
                .firstName("Ada")
                .lastName("Lovelace")
                .dateOfBirth(LocalDate.of(2014, 12, 10))
                .gender(Gender.FEMALE)
                .enrollmentStatus(status)
                .admissionDate(LocalDate.of(2025, 9, 1))
                .customFields(new LinkedHashMap<>())
                .build();
    }

    private void stubStudent(StudentProfile student) {
        when(studentRepository.findByIdAndBranchId(studentId, branchId)).thenReturn(Optional.of(student));
        when(studentRepository.save(any(StudentProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(parentMappingRepository.findFirstByStudentProfileId(studentId)).thenReturn(Optional.empty());
    }

    @Test
    void updatesCustomFieldsWhenTheStudentHasNoParentMapping() {
        StudentProfile student = student(EnrollmentStatus.ACTIVE);
        stubStudent(student);
        Map<String, Object> validated = Map.of("blood_group", "O+");
        when(customFieldService.validateForUpdate(eq(FormPurpose.STUDENT_ONBOARDING), any(), any()))
                .thenReturn(validated);

        assertDoesNotThrow(() -> service.updateProfile(
                studentId,
                new StudentUpdateRequest(null, null, null, null, null, null, Map.of("blood_group", "O+"))));

        assertEquals(validated, student.getCustomFields());
        verify(studentRepository).save(student);
        verify(internalNotificationRepository, never()).save(any());
        verify(notificationService, never()).sendEmailNotification(any(), any());
    }

    @Test
    void statusChangeWithoutAParentIsAppliedAndSkipsParentNotifications() {
        StudentProfile student = student(EnrollmentStatus.ACTIVE);
        stubStudent(student);

        assertDoesNotThrow(() -> service.updateProfile(
                studentId,
                new StudentUpdateRequest(null, null, null, null, EnrollmentStatus.SUSPENDED, 3, null)));

        assertEquals(EnrollmentStatus.SUSPENDED, student.getEnrollmentStatus());
        verify(internalNotificationRepository, never()).save(any());
        verify(notificationService, never()).sendEmailNotification(any(), any());
    }

    @Test
    void statusChangeWithAParentStillNotifiesAndEmails() {
        StudentProfile student = student(EnrollmentStatus.ACTIVE);
        stubStudent(student);
        User parent = User.builder().id(UUID.randomUUID()).email("parent@example.com").build();
        when(parentMappingRepository.findFirstByStudentProfileId(studentId))
                .thenReturn(Optional.of(ParentStudentMapping.builder()
                        .parent(parent)
                        .studentProfile(student)
                        .build()));

        service.updateProfile(studentId,
                new StudentUpdateRequest(null, null, null, null, EnrollmentStatus.SUSPENDED, 3, null));

        verify(internalNotificationRepository).save(any());
        verify(notificationService).sendEmailNotification(any(), any());
    }

    private ClassSection classSection() {
        return ClassSection.builder()
                .id(sectionId)
                .name("JSS1 A")
                .organization(organization())
                .branch(Branch.builder().id(branchId).name("Main Campus").build())
                .classes(Classes.builder().id(UUID.randomUUID()).name("JSS1").build())
                .academicSession(AcademicSession.builder().id(UUID.randomUUID()).name("2025/2026").build())
                .build();
    }

    private MockMultipartFile spreadsheet(String dateOfBirth) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Students");
            Row header = sheet.createRow(0);
            String[] headers = {"First Name", "Other Names", "Last Name", "Gender", "Date of Birth", "Admission Number"};
            for (int column = 0; column < headers.length; column++) {
                header.createCell(column).setCellValue(headers[column]);
            }
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("Ada");
            row.createCell(1).setCellValue("");
            row.createCell(2).setCellValue("Lovelace");
            row.createCell(3).setCellValue("F");
            row.createCell(4).setCellValue(dateOfBirth);
            row.createCell(5).setCellValue("ADM-1");

            workbook.write(output);
            return new MockMultipartFile("file", "students.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray());
        }
    }

    private void stubImport(ClassSection section) {
        when(classSectionRepository.findByIdAndBranchId(sectionId, branchId)).thenReturn(Optional.of(section));
        when(studentRepository.findByBranchIdAndAdmissionNumber(branchId, "ADM-1")).thenReturn(Optional.empty());
        when(studentRepository.saveAndFlush(any(StudentProfile.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void bulkImportRejectsAnImpossibleCalendarDate() throws Exception {
        stubImport(classSection());

        String summary = service.importBulkStudents(sectionId, null, spreadsheet("31/02/2020"));

        assertTrue(summary.contains("0 processing passes successful, 1 failed"), summary);
        assertTrue(summary.contains("Invalid or missing Date of Birth"), summary);
        verify(studentRepository, never()).saveAndFlush(any());
    }

    @Test
    void bulkImportAcceptsAValidLeapDay() throws Exception {
        stubImport(classSection());

        String summary = service.importBulkStudents(sectionId, null, spreadsheet("29/02/2024"));

        assertTrue(summary.contains("1 processing passes successful, 0 failed"), summary);
        ArgumentCaptor<StudentProfile> captor = ArgumentCaptor.forClass(StudentProfile.class);
        verify(studentRepository).saveAndFlush(captor.capture());
        verify(organizationRepository, atLeastOnce()).findByIdWithLock(any());
        assertEquals(LocalDate.of(2024, 2, 29), captor.getValue().getDateOfBirth());
    }

    @Test
    void bulkImportCannotUpdateAnExistingStudentOutsideTheCallersResourceScope() throws Exception {
        ClassSection targetSection = classSection();
        stubImport(targetSection);
        StudentProfile existing = student(EnrollmentStatus.ACTIVE);
        existing.setFirstName("Original");
        ClassSection otherSection = ClassSection.builder()
                .id(UUID.randomUUID())
                .organization(organization())
                .branch(targetSection.getBranch())
                .build();
        existing.setCurrentClassSection(otherSection);
        when(studentRepository.findByBranchIdAndAdmissionNumber(branchId, "ADM-1"))
                .thenReturn(Optional.of(existing));
        when(authorizationService.hasPermission(userId, organizationId, branchId, "STUDENT_UPDATE"))
                .thenReturn(true);
        when(authorizationService.getAccessibleResourceIds(
                userId, organizationId, branchId, "STUDENT_UPDATE", ResourceType.CLASS_SECTION))
                .thenReturn(new ResourceAccess(false, Set.of()));
        when(authorizationService.getAccessibleResourceIds(
                userId, organizationId, branchId, "STUDENT_UPDATE", ResourceType.STUDENT))
                .thenReturn(new ResourceAccess(false, Set.of()));

        String summary = service.importBulkStudents(sectionId, null, spreadsheet("29/02/2024"));

        assertTrue(summary.contains("0 processing passes successful, 1 failed"), summary);
        assertEquals("Original", existing.getFirstName());
        assertEquals(otherSection, existing.getCurrentClassSection());
        verify(studentRepository, never()).saveAndFlush(any(StudentProfile.class));
    }

    @Test
    void bulkImportAcceptsAnIsoDate() throws Exception {
        stubImport(classSection());

        String summary = service.importBulkStudents(sectionId, null, spreadsheet("2024-02-29"));

        assertTrue(summary.contains("1 processing passes successful, 0 failed"), summary);
        ArgumentCaptor<StudentProfile> captor = ArgumentCaptor.forClass(StudentProfile.class);
        verify(studentRepository).saveAndFlush(captor.capture());
        verify(organizationRepository, atLeastOnce()).findByIdWithLock(any());
        assertEquals(LocalDate.of(2024, 2, 29), captor.getValue().getDateOfBirth());
    }

    @Test
    void bulkImportRejectsAnImpossibleIsoDate() throws Exception {
        stubImport(classSection());

        String summary = service.importBulkStudents(sectionId, null, spreadsheet("2023-02-29"));

        assertTrue(summary.contains("0 processing passes successful, 1 failed"), summary);
        verify(studentRepository, never()).saveAndFlush(any());
    }
}
