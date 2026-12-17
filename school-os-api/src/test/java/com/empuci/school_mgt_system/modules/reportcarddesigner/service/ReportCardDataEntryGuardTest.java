package com.empuci.school_mgt_system.modules.reportcarddesigner.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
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
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportCardDataEntryGuardTest {
    private static final UUID ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID BRANCH_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID STUDENT_ID = UUID.randomUUID();
    private static final UUID TERM_ID = UUID.randomUUID();
    private static final UUID SECTION_ID = UUID.randomUUID();
    private static final UUID RESULT_ID = UUID.randomUUID();

    @Mock private StudentProfileRepository students;
    @Mock private TermRepository terms;
    @Mock private TermResultRepository results;
    @Mock private AuthorizationService authorization;
    @Mock private SecurityContextHelper security;

    private ReportCardDataEntryGuard guard;
    private StudentProfile student;

    @BeforeEach
    void setUp() {
        guard = new ReportCardDataEntryGuard(students, terms, results, authorization, security);
        TenantContext.setOrganizationId(ORGANIZATION_ID);
        BranchContext.setBranchId(BRANCH_ID);
        Organization organization = Organization.builder().id(ORGANIZATION_ID).build();
        Branch branch = Branch.builder().id(BRANCH_ID).organization(organization).build();
        ClassSection section = ClassSection.builder().id(SECTION_ID)
                .organization(organization).branch(branch).isActive(true).build();
        student = StudentProfile.builder().id(STUDENT_ID)
                .organization(organization).branch(branch).currentClassSection(section).build();

        when(security.getAuthenticatedUserId()).thenReturn(USER_ID);
        org.mockito.Mockito.lenient().when(students.findByIdInActiveBranch(STUDENT_ID)).thenReturn(Optional.of(student));
        org.mockito.Mockito.lenient().when(terms.findByIdAndOrganizationId(TERM_ID, ORGANIZATION_ID))
                .thenReturn(Optional.of(new Term()));
    }

    @AfterEach
    void clearRequestContexts() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void appointmentAccessAllowsStudentCurrentlyInAnAppointedSection() {
        when(authorization.hasResourceAccess(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.CLASS_SECTION, SECTION_ID)).thenReturn(true);

        assertTrue(guard.hasAccess(STUDENT_ID, TERM_ID, "REPORT_CARD_CUSTOM_DATA_ENTRY"));
    }

    @Test
    void unappointedCurrentSectionDoesNotGrantStudentDataAccess() {
        when(authorization.hasAssignmentResourceAccess(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.STUDENT, STUDENT_ID)).thenReturn(false);
        when(authorization.hasResourceAccess(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.CLASS_SECTION, SECTION_ID)).thenReturn(false);
        when(results.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID)).thenReturn(Optional.empty());

        assertFalse(guard.hasAccess(STUDENT_ID, TERM_ID, "REPORT_CARD_CUSTOM_DATA_ENTRY"));
    }

    @Test
    void explicitlyAssignedSectionScopeRemainsAvailable() {
        when(authorization.hasAssignmentResourceAccess(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.STUDENT, STUDENT_ID)).thenReturn(false);
        when(authorization.hasResourceAccess(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.CLASS_SECTION, SECTION_ID)).thenReturn(true);

        assertTrue(guard.hasAccess(STUDENT_ID, TERM_ID, "REPORT_CARD_CUSTOM_DATA_ENTRY"));
    }

    @Test
    void currentAppointmentCannotReadHistoricalDataFromAnUnappointedResultSection() {
        UUID appointedCurrentSectionId = UUID.randomUUID();
        student.setCurrentClassSection(ClassSection.builder().id(appointedCurrentSectionId)
                .organization(student.getOrganization()).branch(student.getBranch()).isActive(true).build());
        ClassSection historicalSection = ClassSection.builder().id(SECTION_ID)
                .organization(student.getOrganization()).branch(student.getBranch()).isActive(true).build();
        TermResult result = TermResult.builder().id(RESULT_ID).classSection(historicalSection).build();
        when(results.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID)).thenReturn(Optional.of(result));
        when(authorization.hasAssignmentResourceAccess(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.STUDENT, STUDENT_ID)).thenReturn(false);
        when(authorization.hasResourceAccess(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.CLASS_SECTION, SECTION_ID)).thenReturn(false);
        when(authorization.hasAssignmentResourceAccess(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.RESULT, RESULT_ID)).thenReturn(false);

        assertFalse(guard.hasAccess(STUDENT_ID, TERM_ID, "REPORT_CARD_CUSTOM_DATA_ENTRY"));
    }

    @Test
    void appointmentForHistoricalResultSectionAllowsItsDataAccess() {
        ClassSection resultSection = ClassSection.builder().id(SECTION_ID)
                .organization(student.getOrganization()).branch(student.getBranch()).isActive(true).build();
        TermResult result = TermResult.builder().id(RESULT_ID).classSection(resultSection).build();
        when(results.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID)).thenReturn(Optional.of(result));
        when(authorization.hasAssignmentResourceAccess(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.STUDENT, STUDENT_ID)).thenReturn(false);
        when(authorization.hasResourceAccess(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.CLASS_SECTION, SECTION_ID)).thenReturn(true);

        assertTrue(guard.hasAccess(STUDENT_ID, TERM_ID, "REPORT_CARD_CUSTOM_DATA_ENTRY"));
    }

    @Test
    void unrelatedOrganizationScopeDoesNotBypassStudentResourceAuthorization() {
        org.mockito.Mockito.lenient().when(authorization.hasOrganizationScope(USER_ID, ORGANIZATION_ID)).thenReturn(true);
        when(authorization.hasAssignmentResourceAccess(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.STUDENT, STUDENT_ID)).thenReturn(false);
        when(authorization.hasResourceAccess(USER_ID, ORGANIZATION_ID, BRANCH_ID,
                "REPORT_CARD_CUSTOM_DATA_ENTRY", ResourceType.CLASS_SECTION, SECTION_ID)).thenReturn(false);
        when(results.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID)).thenReturn(Optional.empty());

        assertThrows(AccessDeniedException.class,
                () -> guard.require(ORGANIZATION_ID, STUDENT_ID, TERM_ID, "REPORT_CARD_CUSTOM_DATA_ENTRY"));
        verify(authorization, never()).hasOrganizationScope(USER_ID, ORGANIZATION_ID);
    }

    @Test
    void termWideDataRequiresUnrestrictedOrganizationPermission() {
        when(authorization.hasUnrestrictedOrganizationPermission(
                USER_ID, ORGANIZATION_ID, "REPORT_CARD_CUSTOM_DATA_ENTRY")).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> guard.requireOrganizationWidePermission(
                ORGANIZATION_ID, TERM_ID, "REPORT_CARD_CUSTOM_DATA_ENTRY"));

        when(authorization.hasUnrestrictedOrganizationPermission(
                USER_ID, ORGANIZATION_ID, "REPORT_CARD_CUSTOM_DATA_ENTRY")).thenReturn(true);
        assertDoesNotThrow(() -> guard.requireOrganizationWidePermission(
                ORGANIZATION_ID, TERM_ID, "REPORT_CARD_CUSTOM_DATA_ENTRY"));
    }
}
