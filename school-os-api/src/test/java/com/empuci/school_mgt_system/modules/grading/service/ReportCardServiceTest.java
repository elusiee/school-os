package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceRecord;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.AttendanceRecordRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardResponse;
import com.empuci.school_mgt_system.modules.grading.dto.request.ResultOverrideRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.ResultStatusUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.TermResultResponse;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.entity.GradeScale;
import com.empuci.school_mgt_system.modules.grading.entity.StudentScore;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.entity.TermResultStatus;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.grading.repository.GradeScaleRepository;
import com.empuci.school_mgt_system.modules.grading.repository.ResultOverrideLogRepository;
import com.empuci.school_mgt_system.modules.grading.repository.StudentScoreRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.entity.Gender;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Covers the report-card read path for both the staff and student endpoints.
 *
 * <p>The four student IDs in {@link #missingReportCardStudentsAreNotServerErrors(String)}
 * are the exact IDs that returned HTTP 500 during the November 2026 ZAP scan.</p>
 */
@ExtendWith(MockitoExtension.class)
class ReportCardServiceTest {

    private static final UUID ORG_ID = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID OTHER_ORG_ID = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final UUID BRANCH_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID OTHER_BRANCH_ID = UUID.fromString("20000000-0000-4000-8000-000000000002");
    private static final UUID STUDENT_ID = UUID.fromString("b0000000-0000-4000-8000-000000000002");
    private static final UUID SECOND_STUDENT_ID = UUID.fromString("b0000000-0000-4000-8000-000000000003");
    private static final UUID TERM_ID = UUID.fromString("60000000-0000-4000-8000-000000000002");
    private static final UUID SECTION_ID = UUID.fromString("80000000-0000-4000-8000-000000000001");
    private static final UUID SESSION_ID = UUID.fromString("50000000-0000-4000-8000-000000000002");
    private static final UUID CLASS_ID = UUID.fromString("70000000-0000-4000-8000-000000000001");
    private static final UUID SUBJECT_ID = UUID.fromString("90000000-0000-4000-8000-000000000001");
    private static final UUID CONFIG_ID = UUID.fromString("a0000000-0000-4000-8000-000000000001");
    private static final UUID RESULT_ID = UUID.fromString("c0000000-0000-4000-8000-000000000001");
    private static final UUID GRADE_SCALE_ID = UUID.fromString("d0000000-0000-4000-8000-000000000001");
    private static final UUID USER_ID = UUID.fromString("30000000-0000-4000-8000-000000000001");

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
    @Mock private ReportCardSignatoryService signatoryService;
    @Mock private PlanEntitlementService planEntitlementService;

    @InjectMocks private ReportCardService service;

    private Organization organization;
    private Branch branch;
    private AcademicSession academicSession;
    private Term term;
    private ClassSection classSection;
    private StudentProfile student;
    private TermResult termResult;
    private AssessmentConfig assessmentConfig;
    private StudentScore studentScore;
    private GradeScale gradeScale;

    @BeforeEach
    void setUp() {
        TenantContext.setOrganizationId(ORG_ID);
        BranchContext.setBranchId(BRANCH_ID);

        organization = Organization.builder()
                .id(ORG_ID)
                .name("Greenfield Academy")
                .slug("greenfield-academy")
                .build();
        branch = Branch.builder()
                .id(BRANCH_ID)
                .name("Main Campus")
                .organization(organization)
                .build();
        academicSession = AcademicSession.builder()
                .id(SESSION_ID)
                .name("2026/2027")
                .organization(organization)
                .build();
        Classes classes = Classes.builder()
                .id(CLASS_ID)
                .name("JSS 1")
                .organization(organization)
                .build();
        classSection = ClassSection.builder()
                .id(SECTION_ID)
                .name("JSS 1A")
                .classes(classes)
                .branch(branch)
                .organization(organization)
                .academicSession(academicSession)
                .build();
        term = Term.builder()
                .id(TERM_ID)
                .name("First Term")
                .status(TermStatus.ACTIVE)
                .startDate(LocalDate.of(2026, 9, 7))
                .endDate(LocalDate.of(2026, 12, 11))
                .sequence(1)
                .academicSession(academicSession)
                .build();
        student = student(STUDENT_ID);
        termResult = TermResult.builder()
                .id(RESULT_ID)
                .studentProfile(student)
                .term(term)
                .classSection(classSection)
                .totalScore(new BigDecimal("90.00"))
                .averageScore(new BigDecimal("90.00"))
                .position(1)
                .status(TermResultStatus.FINALIZED)
                .generatedAt(Instant.now())
                .build();

        Subject subject = Subject.builder()
                .id(SUBJECT_ID)
                .name("Mathematics")
                .code("MTH")
                .organization(organization)
                .build();
        assessmentConfig = AssessmentConfig.builder()
                .id(CONFIG_ID)
                .name("CA 1")
                .weightPercentage(new BigDecimal("20"))
                .maxScore(new BigDecimal("20"))
                .sequence(1)
                .isLocked(true)
                .term(term)
                .subject(subject)
                .organization(organization)
                .branch(branch)
                .academicSession(academicSession)
                .build();
        studentScore = StudentScore.builder()
                .id(UUID.randomUUID())
                .scoreEarned(new BigDecimal("18"))
                .recordedBy(USER_ID)
                .submitted(true)
                .studentProfile(student)
                .classSection(classSection)
                .assessmentConfig(assessmentConfig)
                .build();
        gradeScale = GradeScale.builder()
                .id(GRADE_SCALE_ID)
                .name("A")
                .gradeLabel("A1")
                .minScore(new BigDecimal("70"))
                .maxScore(new BigDecimal("100"))
                .organization(organization)
                .build();
    }

    @AfterEach
    void clearRequestContexts() {
        TenantContext.clear();
        BranchContext.clear();
    }

    private StudentProfile student(UUID studentId) {
        return StudentProfile.builder()
                .id(studentId)
                .organization(organization)
                .branch(branch)
                .currentClassSection(classSection)
                .admissionNumber("GFA/2026/002")
                .firstName("Chioma")
                .lastName("Okoro")
                .gender(Gender.FEMALE)
                .dateOfBirth(LocalDate.of(2012, 1, 1))
                .admissionDate(LocalDate.of(2026, 9, 1))
                .build();
    }

    private void stubStudentAndTerm() {
        when(studentRepository.findByIdInActiveBranch(STUDENT_ID)).thenReturn(Optional.of(student));
        when(termRepository.findByIdAndOrganizationId(TERM_ID, ORG_ID)).thenReturn(Optional.of(term));
    }

    private void stubStaffAuthorization(boolean allowed) {
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(securityHelper.hasAuthority("PARENT_PORTAL_VIEW")).thenReturn(false);
        when(securityHelper.hasAuthority("PARENT_VIEW")).thenReturn(false);
        when(authorizationService.hasResourceAccess(
                eq(USER_ID), eq(ORG_ID), eq(BRANCH_ID), eq("RESULT_VIEW"),
                eq(ResourceType.CLASS_SECTION), eq(SECTION_ID)))
                .thenReturn(allowed);
    }

    private void stubFullReportCard() {
        stubStudentAndTerm();
        stubStaffAuthorization(true);
        when(termResultRepository.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID))
                .thenReturn(Optional.of(termResult));
        when(scoreRepository.findByStudentProfileIdAndClassSectionId(STUDENT_ID, SECTION_ID))
                .thenReturn(List.of(studentScore));
        when(gradeScaleRepository.findMatchingGrade(eq(ORG_ID), any(BigDecimal.class)))
                .thenReturn(Optional.of(gradeScale));
        when(attendanceRepository.findByStudentProfileIdAndDateBetween(
                eq(STUDENT_ID), eq(term.getStartDate()), eq(term.getEndDate())))
                .thenReturn(List.<AttendanceRecord>of());
        when(organizationRepository.findById(ORG_ID)).thenReturn(Optional.of(organization));
    }

    private void assertStatus(HttpStatus expected, Runnable invocation) {
        ResponseStatusException error = assertThrows(ResponseStatusException.class, invocation::run);
        assertEquals(expected, error.getStatusCode());
    }

    @Test
    void overrideFinalizesDraftWithSignatorySnapshot() {
        termResult.setStatus(TermResultStatus.DRAFT);
        when(termResultRepository.findById(RESULT_ID)).thenReturn(Optional.of(termResult));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(authorizationService.hasAssignmentResourceAccess(
                eq(USER_ID), eq(ORG_ID), eq(BRANCH_ID), eq("RESULT_OVERRIDE"),
                eq(ResourceType.CLASS_SECTION), eq(SECTION_ID)))
                .thenReturn(true);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder()
                .id(USER_ID)
                .organization(organization)
                .build()));
        when(termResultRepository.save(any(TermResult.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.overrideTermResult(RESULT_ID, new ResultOverrideRequest(
                new BigDecimal("91.00"), new BigDecimal("91.00"), 1, null, null, "Corrected draft result"), USER_ID);

        verify(signatoryService).captureSnapshot(termResult);
        assertEquals(TermResultStatus.FINALIZED, termResult.getStatus());
    }

    @Test
    void overrideOfAlreadyFinalizedLegacyResultDoesNotCreateRetroactiveSnapshot() {
        when(termResultRepository.findById(RESULT_ID)).thenReturn(Optional.of(termResult));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(authorizationService.hasAssignmentResourceAccess(
                eq(USER_ID), eq(ORG_ID), eq(BRANCH_ID), eq("RESULT_OVERRIDE"),
                eq(ResourceType.CLASS_SECTION), eq(SECTION_ID)))
                .thenReturn(true);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(User.builder()
                .id(USER_ID)
                .organization(organization)
                .build()));
        when(termResultRepository.save(any(TermResult.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.overrideTermResult(RESULT_ID, new ResultOverrideRequest(
                new BigDecimal("91.00"), new BigDecimal("91.00"), 1, null, null, "Corrected finalized result"), USER_ID);

        verifyNoInteractions(signatoryService);
    }

    @Test
    void staffEndpointReturnsAValidReportCard() {
        stubFullReportCard();

        ReportCardResponse response = service.loadStaffReportCard(STUDENT_ID, TERM_ID);

        assertNotNull(response);
        assertEquals(RESULT_ID, response.id());
        assertEquals(STUDENT_ID, response.studentProfile().id());
        assertEquals(TERM_ID, response.term().id());
        assertEquals(SECTION_ID, response.classSection().id());
        assertEquals(1, response.subjects().size());
        assertEquals("Mathematics", response.subjects().get(0).subjectName());
        assertEquals("A1", response.subjects().get(0).gradeLabel());
        assertEquals(TermResultStatus.FINALIZED, response.status());
    }

    @Test
    void studentEndpointReturnsAValidReportCard() {
        stubFullReportCard();

        ReportCardResponse response = service.loadReportCard(STUDENT_ID, TERM_ID);

        assertNotNull(response);
        assertEquals(RESULT_ID, response.id());
        assertEquals("Chioma Okoro", response.studentName());
    }

    @Test
    void appointedSectionScopeCannotReadAStudentWhoHasMovedToAnotherSection() {
        stubStudentAndTerm();
        UUID newSectionId = UUID.randomUUID();
        student.setCurrentClassSection(ClassSection.builder()
                .id(newSectionId).organization(organization).branch(branch).isActive(true).build());
        when(termResultRepository.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID))
                .thenReturn(Optional.of(termResult));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(securityHelper.hasAuthority("PARENT_PORTAL_VIEW")).thenReturn(false);
        when(securityHelper.hasAuthority("PARENT_VIEW")).thenReturn(false);
        when(authorizationService.hasAssignmentResourceAccess(
                USER_ID, ORG_ID, BRANCH_ID, "RESULT_VIEW", ResourceType.STUDENT, STUDENT_ID))
                .thenReturn(false);
        when(authorizationService.hasResourceAccess(
                USER_ID, ORG_ID, BRANCH_ID, "RESULT_VIEW", ResourceType.CLASS_SECTION, SECTION_ID))
                .thenReturn(false);
        when(authorizationService.hasAssignmentResourceAccess(
                USER_ID, ORG_ID, BRANCH_ID, "RESULT_VIEW", ResourceType.RESULT, RESULT_ID))
                .thenReturn(false);

        assertStatus(HttpStatus.NOT_FOUND, () -> service.loadReportCard(STUDENT_ID, TERM_ID));

        verifyNoInteractions(scoreRepository);
    }

    @Test
    void currentAppointmentCannotReadPriorResultFromAnUnappointedSection() {
        stubStudentAndTerm();
        UUID currentAppointedSectionId = UUID.randomUUID();
        student.setCurrentClassSection(ClassSection.builder()
                .id(currentAppointedSectionId).organization(organization).branch(branch).isActive(true).build());
        when(termResultRepository.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID))
                .thenReturn(Optional.of(termResult));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(securityHelper.hasAuthority("PARENT_PORTAL_VIEW")).thenReturn(false);
        when(securityHelper.hasAuthority("PARENT_VIEW")).thenReturn(false);
        org.mockito.Mockito.lenient().when(authorizationService.hasResourceAccess(
                USER_ID, ORG_ID, BRANCH_ID, "RESULT_VIEW", ResourceType.STUDENT, STUDENT_ID))
                .thenReturn(true);
        when(authorizationService.hasAssignmentResourceAccess(
                USER_ID, ORG_ID, BRANCH_ID, "RESULT_VIEW", ResourceType.STUDENT, STUDENT_ID))
                .thenReturn(false);
        when(authorizationService.hasResourceAccess(
                USER_ID, ORG_ID, BRANCH_ID, "RESULT_VIEW", ResourceType.CLASS_SECTION, SECTION_ID))
                .thenReturn(false);
        when(authorizationService.hasAssignmentResourceAccess(
                USER_ID, ORG_ID, BRANCH_ID, "RESULT_VIEW", ResourceType.RESULT, RESULT_ID))
                .thenReturn(false);

        assertStatus(HttpStatus.NOT_FOUND, () -> service.loadReportCard(STUDENT_ID, TERM_ID));

        verifyNoInteractions(scoreRepository);
    }

    @Test
    void linkedParentCanReadTheirChildsReportCardAcrossBranchesWithoutStaffResourceScopes() {
        // The child attends BRANCH_ID, while the parent portal has another campus active.
        BranchContext.setBranchId(OTHER_BRANCH_ID);
        when(studentRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));
        when(termRepository.findByIdAndOrganizationId(TERM_ID, ORG_ID)).thenReturn(Optional.of(term));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(securityHelper.hasAuthority("PARENT_PORTAL_VIEW")).thenReturn(true);
        when(parentStudentMappingRepository.findByParentStudentAndOrganization(USER_ID, STUDENT_ID, ORG_ID))
                .thenReturn(Optional.of(ParentStudentMapping.builder().studentProfile(student).build()));
        when(termResultRepository.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID))
                .thenReturn(Optional.of(termResult));
        when(scoreRepository.findByStudentProfileIdAndClassSectionId(STUDENT_ID, SECTION_ID))
                .thenReturn(List.of(studentScore));
        when(gradeScaleRepository.findMatchingGrade(eq(ORG_ID), any(BigDecimal.class)))
                .thenReturn(Optional.of(gradeScale));
        when(attendanceRepository.findByStudentProfileIdAndDateBetween(any(), any(), any()))
                .thenReturn(List.<AttendanceRecord>of());
        when(organizationRepository.findById(ORG_ID)).thenReturn(Optional.of(organization));

        ReportCardResponse response = service.loadReportCard(STUDENT_ID, TERM_ID);

        assertEquals(RESULT_ID, response.id());
        verify(studentRepository).findById(STUDENT_ID);
        verifyNoInteractions(authorizationService);
    }

    @Test
    void parentWithoutALinkCannotUseStaffScopesToReadAChild() {
        stubStudentAndTerm();
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(securityHelper.hasAuthority("PARENT_PORTAL_VIEW")).thenReturn(true);
        when(parentStudentMappingRepository.findByParentStudentAndOrganization(USER_ID, STUDENT_ID, ORG_ID))
                .thenReturn(Optional.empty());
        when(termResultRepository.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID))
                .thenReturn(Optional.of(termResult));

        assertStatus(HttpStatus.NOT_FOUND, () -> service.loadReportCard(STUDENT_ID, TERM_ID));

        verify(studentRepository).findByIdInActiveBranch(STUDENT_ID);
        verifyNoInteractions(scoreRepository);
    }

    @Test
    void staffEndpointReturnsNotFoundWhenTheReportCardIsNotCompiled() {
        stubStudentAndTerm();
        when(termResultRepository.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID))
                .thenReturn(Optional.empty());

        assertStatus(HttpStatus.NOT_FOUND, () -> service.loadStaffReportCard(STUDENT_ID, TERM_ID));
    }

    @Test
    void studentEndpointReturnsNotFoundWhenTheReportCardIsNotCompiled() {
        stubStudentAndTerm();
        when(termResultRepository.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID))
                .thenReturn(Optional.empty());

        assertStatus(HttpStatus.NOT_FOUND, () -> service.loadReportCard(STUDENT_ID, TERM_ID));
    }

    @Test
    void unknownStudentReturnsNotFoundWithoutQueryingTermsOrResults() {
        when(studentRepository.findByIdInActiveBranch(STUDENT_ID)).thenReturn(Optional.empty());

        assertStatus(HttpStatus.NOT_FOUND, () -> service.loadStaffReportCard(STUDENT_ID, TERM_ID));

        verify(termRepository, never()).findByIdAndOrganizationId(any(), any());
        verifyNoInteractions(termResultRepository);
    }

    @Test
    void unknownTermReturnsNotFoundWithoutQueryingResults() {
        when(studentRepository.findByIdInActiveBranch(STUDENT_ID)).thenReturn(Optional.of(student));
        when(termRepository.findByIdAndOrganizationId(TERM_ID, ORG_ID)).thenReturn(Optional.empty());

        assertStatus(HttpStatus.NOT_FOUND, () -> service.loadStaffReportCard(STUDENT_ID, TERM_ID));

        verifyNoInteractions(termResultRepository);
    }

    @Test
    void studentFromAnotherBranchIsNotFound() {
        // findByIdInActiveBranch is the tenant/branch-scoped lookup, so a branch mismatch is empty.
        BranchContext.setBranchId(OTHER_BRANCH_ID);
        when(studentRepository.findByIdInActiveBranch(STUDENT_ID)).thenReturn(Optional.empty());

        assertStatus(HttpStatus.NOT_FOUND, () -> service.loadReportCard(STUDENT_ID, TERM_ID));

        verify(studentRepository).findByIdInActiveBranch(STUDENT_ID);
        verifyNoInteractions(termResultRepository);
    }

    @Test
    void studentFromAnotherTenantIsNotFound() {
        TenantContext.setOrganizationId(OTHER_ORG_ID);
        when(studentRepository.findByIdInActiveBranch(STUDENT_ID)).thenReturn(Optional.empty());

        assertStatus(HttpStatus.NOT_FOUND, () -> service.loadReportCard(STUDENT_ID, TERM_ID));

        verify(studentRepository).findByIdInActiveBranch(STUDENT_ID);
        verifyNoInteractions(termResultRepository);
    }

    @Test
    void staffWithoutResultResourceScopeGetsNotFoundAndNoReportCardData() {
        stubStudentAndTerm();
        stubStaffAuthorization(false);
        when(termResultRepository.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID))
                .thenReturn(Optional.of(termResult));

        assertStatus(HttpStatus.NOT_FOUND, () -> service.loadStaffReportCard(STUDENT_ID, TERM_ID));

        verifyNoInteractions(scoreRepository);
        verifyNoInteractions(organizationRepository);
    }

    @Test
    void compiledResultWithoutSubmittedScoresReturnsConflictNotServerError() {
        stubStudentAndTerm();
        stubStaffAuthorization(true);
        when(termResultRepository.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID))
                .thenReturn(Optional.of(termResult));
        when(scoreRepository.findByStudentProfileIdAndClassSectionId(STUDENT_ID, SECTION_ID))
                .thenReturn(List.of());

        assertStatus(HttpStatus.CONFLICT, () -> service.loadStaffReportCard(STUDENT_ID, TERM_ID));
    }

    @Test
    void compiledResultWithAnInvalidScoreComponentReturnsConflictNotServerError() {
        StudentScore invalid = StudentScore.builder()
                .id(UUID.randomUUID())
                .scoreEarned(new BigDecimal("25"))
                .recordedBy(USER_ID)
                .submitted(true)
                .studentProfile(student)
                .classSection(classSection)
                .assessmentConfig(assessmentConfig)
                .build();
        stubStudentAndTerm();
        stubStaffAuthorization(true);
        when(termResultRepository.findByStudentProfileIdAndTermId(STUDENT_ID, TERM_ID))
                .thenReturn(Optional.of(termResult));
        when(scoreRepository.findByStudentProfileIdAndClassSectionId(STUDENT_ID, SECTION_ID))
                .thenReturn(List.of(invalid));

        assertStatus(HttpStatus.CONFLICT, () -> service.loadStaffReportCard(STUDENT_ID, TERM_ID));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "b0000000-0000-4000-8000-000000000005",
            "b0000000-0000-4000-8000-000000000006",
            "b0000000-0000-4000-8000-000000000007",
            "cadf195f-ed2c-4b10-a483-97502dce690f"
    })
    void missingReportCardStudentsAreNotServerErrors(String studentId) {
        UUID id = UUID.fromString(studentId);
        when(studentRepository.findByIdInActiveBranch(id)).thenReturn(Optional.of(student(id)));
        when(termRepository.findByIdAndOrganizationId(TERM_ID, ORG_ID)).thenReturn(Optional.of(term));
        when(termResultRepository.findByStudentProfileIdAndTermId(id, TERM_ID)).thenReturn(Optional.empty());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.loadStaffReportCard(id, TERM_ID));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        assertTrue(error.getReason().contains("not been compiled"));

        ResponseStatusException studentError = assertThrows(ResponseStatusException.class,
                () -> service.loadReportCard(id, TERM_ID));
        assertEquals(HttpStatus.NOT_FOUND, studentError.getStatusCode());
    }

    @Test
    void twoDifferentStudentsInTheSameTermAreLookedUpIndependently() {
        when(studentRepository.findByIdInActiveBranch(SECOND_STUDENT_ID))
                .thenReturn(Optional.of(student(SECOND_STUDENT_ID)));
        when(termRepository.findByIdAndOrganizationId(TERM_ID, ORG_ID)).thenReturn(Optional.of(term));
        when(termResultRepository.findByStudentProfileIdAndTermId(SECOND_STUDENT_ID, TERM_ID))
                .thenReturn(Optional.empty());

        assertStatus(HttpStatus.NOT_FOUND, () -> service.loadStaffReportCard(SECOND_STUDENT_ID, TERM_ID));
    }

    @Test
    void finalizingSelectedTermFinalizesEveryDraftInAuthorizedBranchScope() {
        TermResult first = TermResult.builder().id(UUID.randomUUID()).studentProfile(student)
                .classSection(classSection).term(term).status(TermResultStatus.DRAFT).build();
        StudentProfile secondStudent = student(SECOND_STUDENT_ID);
        TermResult second = TermResult.builder().id(UUID.randomUUID()).studentProfile(secondStudent)
                .classSection(classSection).term(term).status(TermResultStatus.DRAFT).build();
        when(termRepository.findByIdAndOrganizationId(TERM_ID, ORG_ID)).thenReturn(Optional.of(term));
        when(termResultRepository.findByTermIdAndStatus(TERM_ID, TermResultStatus.DRAFT)).thenReturn(List.of(first, second));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(authorizationService.hasResourceAccess(USER_ID, ORG_ID, BRANCH_ID, "RESULT_PUBLISH",
                ResourceType.CLASS_SECTION, SECTION_ID)).thenReturn(true);

        service.finalizeReportCard(TERM_ID);

        assertEquals(TermResultStatus.FINALIZED, first.getStatus());
        assertEquals(TermResultStatus.FINALIZED, second.getStatus());
        verify(termResultRepository).findByTermIdAndStatus(TERM_ID, TermResultStatus.DRAFT);
        verify(termResultRepository).saveAll(List.of(first, second));
        verify(termRepository, never()).findByAcademicSessionIdAndStatus(any(), any());
    }

    @Test
    void finalizationChecksAllSectionsBeforeChangingAnyResult() {
        UUID secondSectionId = UUID.randomUUID();
        ClassSection secondSection = ClassSection.builder().id(secondSectionId).name("JSS 1B")
                .branch(branch).organization(organization).build();
        TermResult first = TermResult.builder().id(UUID.randomUUID()).studentProfile(student)
                .classSection(classSection).term(term).status(TermResultStatus.DRAFT).build();
        TermResult second = TermResult.builder().id(UUID.randomUUID()).studentProfile(student(SECOND_STUDENT_ID))
                .classSection(secondSection).term(term).status(TermResultStatus.DRAFT).build();
        when(termRepository.findByIdAndOrganizationId(TERM_ID, ORG_ID)).thenReturn(Optional.of(term));
        when(termResultRepository.findByTermIdAndStatus(TERM_ID, TermResultStatus.DRAFT)).thenReturn(List.of(first, second));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        when(authorizationService.hasResourceAccess(USER_ID, ORG_ID, BRANCH_ID, "RESULT_PUBLISH",
                ResourceType.CLASS_SECTION, SECTION_ID)).thenReturn(true);

        assertThrows(ResponseStatusException.class, () -> service.finalizeReportCard(TERM_ID));

        assertEquals(TermResultStatus.DRAFT, first.getStatus());
        assertEquals(TermResultStatus.DRAFT, second.getStatus());
        verify(termResultRepository, never()).saveAll(any());
    }

    @Test
    void draftRemarksUpdateRequiresResultUpdateAndDoesNotRequireFinalizationEntitlement() {
        TermResult draft = TermResult.builder().id(RESULT_ID).studentProfile(student)
                .classSection(classSection).term(term).status(TermResultStatus.DRAFT).build();
        when(termResultRepository.findById(RESULT_ID)).thenReturn(Optional.of(draft));
        when(termResultRepository.save(any(TermResult.class))).thenAnswer(inv -> inv.getArgument(0));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        org.mockito.Mockito.lenient().when(authorizationService.hasResourceAccess(
                eq(USER_ID), eq(ORG_ID), eq(BRANCH_ID), eq("RESULT_UPDATE"),
                any(ResourceType.class), any(UUID.class))).thenReturn(true);
        org.mockito.Mockito.lenient().when(authorizationService.hasResourceAccess(
                eq(USER_ID), eq(ORG_ID), eq(BRANCH_ID), eq("RESULT_PUBLISH"),
                any(ResourceType.class), any(UUID.class))).thenReturn(false);

        TermResultResponse response = service.updateResultStatus(RESULT_ID,
                new ResultStatusUpdateRequest("DRAFT", null, null, "  Focused student.  ", "  Keep it up. "));

        assertEquals("Focused student.", response.teacherRemark());
        assertEquals("Keep it up.", response.principalRemark());
        assertEquals(TermResultStatus.DRAFT, response.status());
        verify(planEntitlementService, never()).assertFeatureAllowed(any(), eq(PlanEntitlementService.RESULT_FINALIZATION), any());
    }

    @Test
    void draftRemarksUpdateRejectsPublishOnlyCallerWithoutResultUpdate() {
        TermResult draft = TermResult.builder().id(RESULT_ID).studentProfile(student)
                .classSection(classSection).term(term).status(TermResultStatus.DRAFT).build();
        when(termResultRepository.findById(RESULT_ID)).thenReturn(Optional.of(draft));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        org.mockito.Mockito.lenient().when(authorizationService.hasResourceAccess(
                eq(USER_ID), eq(ORG_ID), eq(BRANCH_ID), eq("RESULT_PUBLISH"),
                any(ResourceType.class), any(UUID.class))).thenReturn(true);
        org.mockito.Mockito.lenient().when(authorizationService.hasResourceAccess(
                eq(USER_ID), eq(ORG_ID), eq(BRANCH_ID), eq("RESULT_UPDATE"),
                any(ResourceType.class), any(UUID.class))).thenReturn(false);

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.updateResultStatus(RESULT_ID,
                        new ResultStatusUpdateRequest("DRAFT", null, null, "Teacher note", null)));

        verify(termResultRepository, never()).save(any());
    }

    @Test
    void draftUpdateCannotReopenOrModifyFinalizedResult() {
        when(termResultRepository.findById(RESULT_ID)).thenReturn(Optional.of(termResult));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        org.mockito.Mockito.lenient().when(authorizationService.hasResourceAccess(
                eq(USER_ID), eq(ORG_ID), eq(BRANCH_ID), eq("RESULT_UPDATE"),
                any(ResourceType.class), any(UUID.class))).thenReturn(true);

        assertThrows(ConflictException.class,
                () -> service.updateResultStatus(RESULT_ID,
                        new ResultStatusUpdateRequest("DRAFT", null, null, "Bypass attempt", null)));

        verify(planEntitlementService).assertFeatureAllowed(ORG_ID, PlanEntitlementService.RESULT_FINALIZATION, "result finalization");
        verify(termResultRepository, never()).save(any());
    }

    @Test
    void finalizingSingleResultRequiresFinalizationEntitlementAndPublishPermission() {
        TermResult draft = TermResult.builder().id(RESULT_ID).studentProfile(student)
                .classSection(classSection).term(term).status(TermResultStatus.DRAFT).build();
        User actor = User.builder().id(USER_ID).organization(organization).build();
        when(termResultRepository.findById(RESULT_ID)).thenReturn(Optional.of(draft));
        when(termResultRepository.save(any(TermResult.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(actor));
        when(securityHelper.getAuthenticatedUserId()).thenReturn(USER_ID);
        org.mockito.Mockito.lenient().when(authorizationService.hasResourceAccess(
                eq(USER_ID), eq(ORG_ID), eq(BRANCH_ID), eq("RESULT_PUBLISH"),
                any(ResourceType.class), any(UUID.class))).thenReturn(true);
        org.mockito.Mockito.lenient().when(authorizationService.hasResourceAccess(
                eq(USER_ID), eq(ORG_ID), eq(BRANCH_ID), eq("RESULT_UPDATE"),
                any(ResourceType.class), any(UUID.class))).thenReturn(false);

        TermResultResponse response = service.updateResultStatus(RESULT_ID,
                new ResultStatusUpdateRequest("FINALIZED", null, null, "Good work", "Promoted"));

        assertEquals(TermResultStatus.FINALIZED, response.status());
        assertEquals("Good work", response.teacherRemark());
        assertEquals("Promoted", response.principalRemark());
        verify(planEntitlementService).assertFeatureAllowed(ORG_ID, PlanEntitlementService.RESULT_FINALIZATION, "result finalization");
    }
}
