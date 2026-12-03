package com.empuci.school_mgt_system.modules.student.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.AttendanceRecordRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.finance.repository.FeeStructureRepository;
import com.empuci.school_mgt_system.modules.finance.repository.StudentBillRepository;
import com.empuci.school_mgt_system.modules.forms.service.CustomFieldService;
import com.empuci.school_mgt_system.modules.grading.repository.GradeScaleRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.dto.request.AdmissionConfig;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentEnrollmentHistoryRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Year;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class StudentLifecycleServiceAdmissionNumberTest {

    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();

    private final ObjectMapper objectMapper = new ObjectMapper();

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
    }

    private AdmissionConfig config(String format) {
        AdmissionConfig config = new AdmissionConfig();
        config.setFormat(format);
        config.setAdmissionNumberPrefix("SCH");
        config.setAdmissionNumberSeparator("-");
        config.setPaddingLength(4);
        config.setCurrentSequenceCounter(1);
        config.setSequenceReset("NEVER");
        config.setLastSequenceYear(Year.now().getValue());
        return config;
    }

    private Organization organization(AdmissionConfig config) {
        Map<String, Object> branding = new HashMap<>();
        branding.put("admissionConfig", objectMapper.convertValue(config, Map.class));
        return Organization.builder()
                .id(organizationId)
                .name("Greenfield School")
                .slug("greenfield")
                .brandingConfig(branding)
                .build();
    }

    private Branch branch(String name, String code) {
        return Branch.builder().id(branchId).name(name).code(code).build();
    }

    private void stubGeneration(Organization organization, Branch branch) {
        when(organizationRepository.findByIdWithLock(organizationId)).thenReturn(Optional.of(organization));
        when(organizationRepository.save(any(Organization.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(studentRepository.existsByBranchIdAndAdmissionNumber(eq(branchId), anyString())).thenReturn(false);
        if (branch != null) {
            when(branchRepository.findByIdAndOrganizationId(branchId, organizationId))
                    .thenReturn(Optional.of(branch));
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> savedAdmissionConfig() {
        ArgumentCaptor<Organization> captor = ArgumentCaptor.forClass(Organization.class);
        verify(organizationRepository).save(captor.capture());
        return (Map<String, Object>) captor.getValue().getBrandingConfig().get("admissionConfig");
    }

    @Test
    void legacyFormatProducesTheSameNumberAndDoesNotLookUpABranchCode() {
        AdmissionConfig config = config("{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");
        Organization organization = organization(config);
        stubGeneration(organization, null);

        String number = service.generateUniqueAdmissionNumber(organizationId, branchId);

        assertEquals("SCH-" + Year.now().getValue() + "-0001", number);
        verify(branchRepository, never()).findByIdAndOrganizationId(any(), any());
    }

    @Test
    void branchFormatUsesTheCodeOfTheAdmissionBranch() {
        AdmissionConfig config = config("{PREFIX}{SEPARATOR}{BRANCH}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");
        Organization organization = organization(config);
        stubGeneration(organization, branch("Main Campus", "MAIN"));

        String number = service.generateUniqueAdmissionNumber(organizationId, branchId);

        assertEquals("SCH-MAIN-" + Year.now().getValue() + "-0001", number);
        verify(branchRepository).findByIdAndOrganizationId(branchId, organizationId);
    }

    @Test
    void rejectsAdmissionWhenTheAdmissionBranchHasNoCode() {
        AdmissionConfig config = config("{PREFIX}{SEPARATOR}{BRANCH}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");
        Organization organization = organization(config);
        when(organizationRepository.findByIdWithLock(organizationId)).thenReturn(Optional.of(organization));
        when(branchRepository.findByIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(branch("Aba Campus", null)));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.generateUniqueAdmissionNumber(organizationId, branchId));

        assertTrue(error.getMessage().contains("Aba Campus"));
        assertTrue(error.getMessage().contains("no branch code"));
        verify(organizationRepository, never()).save(any());
        verify(studentRepository, never()).existsByBranchIdAndAdmissionNumber(any(), any());
    }

    @Test
    void rejectsAdmissionWhenTheAdmissionBranchHasAnInvalidCode() {
        AdmissionConfig config = config("{PREFIX}{SEPARATOR}{BRANCH}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");
        Organization organization = organization(config);
        when(organizationRepository.findByIdWithLock(organizationId)).thenReturn(Optional.of(organization));
        when(branchRepository.findByIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(branch("Aba Campus", "aba")));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.generateUniqueAdmissionNumber(organizationId, branchId));

        assertTrue(error.getMessage().contains("invalid branch code"));
        verify(organizationRepository, never()).save(any());
    }

    @Test
    void skipsNumbersAlreadyUsedInsideTheSameBranch() {
        AdmissionConfig config = config("{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");
        Organization organization = organization(config);
        stubGeneration(organization, null);
        when(studentRepository.existsByBranchIdAndAdmissionNumber(eq(branchId), anyString()))
                .thenReturn(true, false);

        String number = service.generateUniqueAdmissionNumber(organizationId, branchId);

        assertEquals("SCH-" + Year.now().getValue() + "-0002", number);
        assertEquals(3, ((Number) savedAdmissionConfig().get("currentSequenceCounter")).intValue());
    }

    @Test
    void duplicateCheckRemainsScopedToTheAdmissionBranch() {
        AdmissionConfig config = config("{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");
        Organization organization = organization(config);
        stubGeneration(organization, null);

        service.generateUniqueAdmissionNumber(organizationId, branchId);

        verify(studentRepository).existsByBranchIdAndAdmissionNumber(
                branchId, "SCH-" + Year.now().getValue() + "-0001");
    }

    @Test
    void yearlyResetStartsAgainAtOne() {
        AdmissionConfig config = config("{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}");
        config.setSequenceReset("YEARLY");
        config.setCurrentSequenceCounter(57);
        config.setLastSequenceYear(Year.now().getValue() - 1);
        Organization organization = organization(config);
        stubGeneration(organization, null);

        String number = service.generateUniqueAdmissionNumber(organizationId, branchId);

        assertEquals("SCH-" + Year.now().getValue() + "-0001", number);
    }

    @Test
    void rejectsAGeneratedNumberThatWouldExceedTheDatabaseColumn() {
        AdmissionConfig config = config("{SEQ}");
        config.setPaddingLength(101);
        Organization organization = organization(config);
        stubGeneration(organization, null);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.generateUniqueAdmissionNumber(organizationId, branchId));

        assertTrue(error.getMessage().contains("maximum is 100"));
        verify(organizationRepository, never()).save(any());
    }
}
