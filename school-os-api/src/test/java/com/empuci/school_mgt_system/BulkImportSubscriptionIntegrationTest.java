package com.empuci.school_mgt_system;

import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.SectionCategory;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.admin.entity.EntitlementOverride;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.PlanResourceAssignment;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.repository.EntitlementOverrideRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceAssignmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanResourceRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.repository.StudentEnrollmentHistoryRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.JwtService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** API-level bulk-import coverage for feature entitlement, RBAC and tenant isolation. */
@SpringBootTest(properties = {
        "app.datasource.school.hikari.maximum-pool-size=10",
        "app.datasource.admin.hikari.maximum-pool-size=5"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class BulkImportSubscriptionIntegrationTest {

    private static final String ORIGIN = "http://localhost:5173";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private BranchRepository branchRepository;
    @Autowired private ClassesRepository classesRepository;
    @Autowired private ClassSectionRepository classSectionRepository;
    @Autowired private AcademicSessionRepository academicSessionRepository;
    @Autowired private TermRepository termRepository;
    @Autowired private StudentProfileRepository studentRepository;
    @Autowired private StudentEnrollmentHistoryRepository historyRepository;
    @Autowired private InternalNotificationRepository notificationRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private PlanResourceRepository resourceRepository;
    @Autowired private PlanResourceAssignmentRepository assignmentRepository;
    @Autowired private SubscriptionRepository subscriptionRepository;
    @Autowired private EntitlementOverrideRepository overrideRepository;
    @Autowired private PlanEntitlementService entitlementService;

    @MockitoBean private AuthorizationService authorizationService;
    @MockitoBean private SecurityContextHelper securityHelper;
    @MockitoBean private NotificationService mailNotifications;

    private Organization organization;
    private Branch branch;
    private ClassSection section;
    private Term term;
    private Plan plan;
    private EntitlementOverride flagOverride;
    private final UUID userId = UUID.randomUUID();
    private final String unique = UUID.randomUUID().toString().substring(0, 8);

    @BeforeEach
    void setUp() {
        organization = organizationRepository.save(Organization.builder()
                .name("Import School " + unique).slug("import-" + unique).hasBranches(false).build());
        branch = branchRepository.save(Branch.builder()
                .organization(organization).name("Main Campus").code("MAIN")
                .timezone("UTC").isDefault(true).build());
        AcademicSession session = academicSessionRepository.save(AcademicSession.builder()
                .organization(organization).name("2026/2027")
                .startDate(LocalDate.of(2026, 9, 1)).endDate(LocalDate.of(2027, 7, 31))
                .isCurrent(true).build());
        Classes schoolClass = classesRepository.save(Classes.builder()
                .organization(organization).name("JSS 1").sectionCategory(SectionCategory.JUNIOR_SECONDARY)
                .sequence(1).build());
        section = classSectionRepository.save(ClassSection.builder()
                .organization(organization).branch(branch).classes(schoolClass)
                .academicSession(session).name("JSS 1 A").capacity(100).build());
        term = termRepository.save(Term.builder()
                .academicSession(session).name("First Term").status(TermStatus.ACTIVE)
                .startDate(LocalDate.of(2026, 9, 1)).endDate(LocalDate.of(2026, 12, 15)).sequence(1).build());

        plan = planRepository.save(Plan.builder()
                .name("Import Plan " + unique).code("IMPORT_" + unique.toUpperCase())
                .price(java.math.BigDecimal.ZERO).currency("NGN").billingInterval("MONTHLY")
                .isActive(true).isPublic(false).build());
        setLimit("max_students", 1);
        setFlag("student_bulk_import", "true");
        subscriptionRepository.save(Subscription.builder()
                .organizationId(organization.getId()).plan(plan).status("ACTIVE")
                .startDate(OffsetDateTime.now()).endDate(OffsetDateTime.now().plusMonths(1)).build());
        entitlementService.evict(organization.getId());

        when(authorizationService.getUserPermissions(eq(userId), eq(organization.getId()), any()))
                .thenReturn(Set.of("STUDENT_CREATE"));
        when(authorizationService.hasPermission(userId, organization.getId(), branch.getId(), "STUDENT_CREATE"))
                .thenReturn(true);
        when(authorizationService.hasBranchAccess(userId, organization.getId(), branch.getId())).thenReturn(true);
        when(authorizationService.getAccessibleResourceIds(any(), any(), any(), anyString(), any()))
                .thenReturn(new ResourceAccess(true, Set.of()));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(securityHelper.getAuthenticatedOrganizationId()).thenReturn(organization.getId());
        when(securityHelper.getAuthenticatedUser()).thenReturn(
                new AuthenticatedUser(userId, organization.getId(), "user@school.edu"));
    }

    @AfterEach
    void tearDown() {
        subscriptionRepository.findByOrganizationId(organization.getId()).forEach(subscriptionRepository::delete);
        if (flagOverride != null) overrideRepository.delete(flagOverride);
        assignmentRepository.findByPlan_IdOrderByResource_CodeAsc(plan.getId()).forEach(assignmentRepository::delete);
        planRepository.deleteById(plan.getId());
        notificationRepository.findByOrganizationIdAndBranchScope(organization.getId(), null, Pageable.unpaged())
                .forEach(notificationRepository::delete);
        studentRepository.findByOrganizationIdAndEnrollmentStatus(organization.getId(), EnrollmentStatus.ACTIVE)
                .forEach(student -> {
                    historyRepository.findByStudentProfileIdOrderByTransferredAtDesc(student.getId())
                            .forEach(historyRepository::delete);
                    studentRepository.delete(student);
                });
        termRepository.deleteById(term.getId());
        classSectionRepository.deleteById(section.getId());
        classesRepository.findAll().stream()
                .filter(item -> item.getOrganization() != null && item.getOrganization().getId().equals(organization.getId()))
                .forEach(classesRepository::delete);
        academicSessionRepository.findAll().stream()
                .filter(item -> item.getOrganization() != null && item.getOrganization().getId().equals(organization.getId()))
                .forEach(academicSessionRepository::delete);
        branchRepository.deleteById(branch.getId());
        organizationRepository.deleteById(organization.getId());
        entitlementService.evict(organization.getId());
    }

    @Test
    void disabledBulkImportFlagIsBlockedByApi() throws Exception {
        disableBulkImport();

        importRequest(token(organization.getId()), spreadsheet(1))
                .andExpect(status().isForbidden());

        assertEquals(0, studentRepository.countByOrganizationIdAndEnrollmentStatus(
                organization.getId(), EnrollmentStatus.ACTIVE));
    }

    @Test
    void insufficientRbacIsBlockedEvenWhenFlagIsEnabled() throws Exception {
        when(authorizationService.hasPermission(userId, organization.getId(), branch.getId(), "STUDENT_CREATE"))
                .thenReturn(false);
        when(authorizationService.getUserPermissions(eq(userId), eq(organization.getId()), any()))
                .thenReturn(Set.of());

        importRequest(token(organization.getId()), spreadsheet(1))
                .andExpect(status().isForbidden());
    }

    @Test
    void entitledSchoolCanImportWithinItsLimit() throws Exception {
        String body = importRequest(token(organization.getId()), spreadsheet(1))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertTrue(body.contains("1 processing passes successful, 0 failed"), body);
        assertEquals(1, studentRepository.countByOrganizationIdAndEnrollmentStatus(
                organization.getId(), EnrollmentStatus.ACTIVE));
    }

    @Test
    void bulkImportCannotExceedStudentLimitAndDoesNotLeavePartialOverflow() throws Exception {
        String body = importRequest(token(organization.getId()), spreadsheet(2))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertTrue(body.contains("1 processing passes successful, 1 failed"), body);
        assertEquals(1, studentRepository.countByOrganizationIdAndEnrollmentStatus(
                organization.getId(), EnrollmentStatus.ACTIVE));
        assertEquals(1, studentRepository.findByOrganizationIdAndEnrollmentStatus(
                organization.getId(), EnrollmentStatus.ACTIVE).stream()
                .mapToLong(student -> historyRepository
                        .findByStudentProfileIdOrderByTransferredAtDesc(student.getId()).size())
                .sum());
    }

    @Test
    void anotherOrganisationCannotUseThisImportRoute() throws Exception {
        importRequest(token(UUID.randomUUID()), spreadsheet(1))
                .andExpect(status().isForbidden());

        assertEquals(0, studentRepository.countByOrganizationIdAndEnrollmentStatus(
                organization.getId(), EnrollmentStatus.ACTIVE));
    }

    private void setLimit(String code, int value) {
        resourceRepository.findByCode(code).ifPresent(resource ->
                assignmentRepository.save(PlanResourceAssignment.builder()
                        .plan(plan).resource(resource).value(String.valueOf(value)).build()));
    }

    private void setFlag(String code, String value) {
        resourceRepository.findByCode(code).ifPresent(resource ->
                assignmentRepository.save(PlanResourceAssignment.builder()
                        .plan(plan).resource(resource).value(value).build()));
    }

    private void disableBulkImport() {
        flagOverride = overrideRepository.save(EntitlementOverride.builder()
                .organizationId(organization.getId())
                .resourceCode("student_bulk_import")
                .value("false")
                .active(true)
                .build());
        entitlementService.evict(organization.getId());
    }

    private String token(UUID organizationId) {
        Organization tokenOrg = Organization.builder().id(organizationId).slug(organization.getSlug()).build();
        User user = User.builder().id(userId).email("user@school.edu").organization(tokenOrg).build();
        return jwtService.generateToken(user, tokenOrg);
    }

    private org.springframework.test.web.servlet.ResultActions importRequest(String token, MockMultipartFile file) throws Exception {
        return mockMvc.perform(multipart("/{slug}/api/v1/students/upload/bulk", organization.getSlug())
                .file(file)
                .param("classSectionId", section.getId().toString())
                .param("termId", term.getId().toString())
                .header("Origin", ORIGIN)
                .header("Authorization", "Bearer " + token)
                .header("X-Active-Branch", branch.getId().toString()));
    }

    private MockMultipartFile spreadsheet(int rows) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Students");
            Row header = sheet.createRow(0);
            String[] headers = {"First Name", "Other Names", "Last Name", "Gender", "Date of Birth", "Admission Number"};
            for (int column = 0; column < headers.length; column++) {
                header.createCell(column).setCellValue(headers[column]);
            }
            for (int index = 1; index <= rows; index++) {
                Row row = sheet.createRow(index);
                row.createCell(0).setCellValue("Student" + index);
                row.createCell(1).setCellValue("");
                row.createCell(2).setCellValue("Imported");
                row.createCell(3).setCellValue("F");
                row.createCell(4).setCellValue("2012-02-2" + index);
                row.createCell(5).setCellValue("IMP-" + unique + "-" + index);
            }
            workbook.write(output);
            return new MockMultipartFile("file", "students.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", output.toByteArray());
        }
    }
}
