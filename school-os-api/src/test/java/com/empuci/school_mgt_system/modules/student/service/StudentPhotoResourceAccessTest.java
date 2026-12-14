package com.empuci.school_mgt_system.modules.student.service;

import com.empuci.school_mgt_system.common.notification.InternalNotificationRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.AttendanceRecordRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.finance.repository.FeeStructureRepository;
import com.empuci.school_mgt_system.modules.finance.repository.StudentBillRepository;
import com.empuci.school_mgt_system.modules.forms.service.CustomFieldService;
import com.empuci.school_mgt_system.modules.grading.repository.GradeScaleRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Student profile photos must follow the same resource isolation as the student directory:
 * a branch-wide STUDENT_VIEW / STUDENT_UPDATE permission is not enough for a caller whose access is
 * limited to specific class sections (including a Class Teacher appointment) or students.
 */
class StudentPhotoResourceAccessTest {

    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID sectionId = UUID.randomUUID();
    private final UUID otherSectionId = UUID.randomUUID();
    private final UUID photoAssetId = UUID.randomUUID();

    private final StudentProfileRepository studentRepository = mock(StudentProfileRepository.class);
    private final SecurityContextHelper securityHelper = mock(SecurityContextHelper.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final ParentPortalAccessService parentPortalAccess = mock(ParentPortalAccessService.class);
    private final AssetService assetService = mock(AssetService.class);

    private StudentLifecycleService service;

    @BeforeEach
    void setUp() {
        service = new StudentLifecycleService(
                studentRepository,
                mock(StudentEnrollmentHistoryRepository.class),
                mock(ParentStudentMappingRepository.class),
                mock(ClassSectionRepository.class),
                mock(FeeStructureRepository.class),
                mock(StudentBillRepository.class),
                mock(OrganizationRepository.class),
                mock(BranchRepository.class),
                new AdmissionNumberFormat(),
                mock(AcademicSessionRepository.class),
                mock(InternalNotificationRepository.class),
                mock(UserRepository.class),
                mock(NotificationService.class),
                mock(ClassesRepository.class),
                securityHelper,
                authorizationService,
                parentPortalAccess,
                mock(AttendanceRecordRepository.class),
                mock(TermResultRepository.class),
                mock(TermRepository.class),
                mock(GradeScaleRepository.class),
                mock(CustomFieldService.class),
                mock(PortalUrlBuilder.class),
                mock(PlanEntitlementService.class),
                assetService,
                mock(AuditService.class));

        TenantContext.setOrganizationId(organizationId);
        BranchContext.setBranchId(branchId);
        when(securityHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(studentRepository.findByIdAndOrganizationId(studentId, organizationId))
                .thenReturn(Optional.of(student()));
        when(authorizationService.hasPermission(eq(userId), eq(organizationId), eq(branchId), anyString()))
                .thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
    }

    // ------------------------------------------------------------------ download

    @Test
    void downloadIsDeniedForStaffWhoseSectionScopeDoesNotIncludeTheStudent() {
        stubAccess("STUDENT_VIEW", new ResourceAccess(false, Set.of(otherSectionId)),
                new ResourceAccess(false, Set.of()));

        assertNotFound(() -> service.profilePhotoContent(studentId));
        verify(assetService, never()).studentPhotoContent(any(), any(), any());
    }

    @Test
    void downloadFailsClosedWhenStaffHaveNoScopeAtAll() {
        stubAccess("STUDENT_VIEW", new ResourceAccess(false, Set.of()), new ResourceAccess(false, Set.of()));

        assertNotFound(() -> service.profilePhotoContent(studentId));
        verify(assetService, never()).studentPhotoContent(any(), any(), any());
    }

    @Test
    void downloadIsAllowedForStaffScopedToTheStudentsCurrentSection() {
        stubAccess("STUDENT_VIEW", new ResourceAccess(false, Set.of(sectionId)),
                new ResourceAccess(false, Set.of()));
        AssetService.AssetContent content = stubPhoto();

        assertThat(service.profilePhotoContent(studentId)).isSameAs(content);
    }

    @Test
    void downloadIsAllowedForStaffWithAnExplicitStudentScope() {
        stubAccess("STUDENT_VIEW", new ResourceAccess(false, Set.of()),
                new ResourceAccess(false, Set.of(studentId)));
        AssetService.AssetContent content = stubPhoto();

        assertThat(service.profilePhotoContent(studentId)).isSameAs(content);
    }

    @Test
    void downloadIsAllowedForUnrestrictedStaff() {
        stubAccess("STUDENT_VIEW", new ResourceAccess(true, Set.of()), new ResourceAccess(false, Set.of()));
        AssetService.AssetContent content = stubPhoto();

        assertThat(service.profilePhotoContent(studentId)).isSameAs(content);
    }

    // ------------------------------------------------------------------ upload / remove

    @Test
    void uploadIsDeniedWhenTheStudentIsOutsideTheCallersUpdateScope() {
        stubAccess("STUDENT_UPDATE", new ResourceAccess(false, Set.of(otherSectionId)),
                new ResourceAccess(false, Set.of()));
        MockMultipartFile file = new MockMultipartFile("file", "p.png", "image/png", new byte[]{1, 2, 3});

        assertNotFound(() -> service.uploadProfilePhoto(studentId, file));
        verify(assetService, never()).upload(any(), any(), any(), any());
        verify(studentRepository, never()).save(any());
    }

    @Test
    void removeIsDeniedWhenTheStudentIsOutsideTheCallersUpdateScope() {
        stubAccess("STUDENT_UPDATE", new ResourceAccess(false, Set.of()), new ResourceAccess(false, Set.of()));

        assertNotFound(() -> service.removeProfilePhoto(studentId));
        verify(studentRepository, never()).save(any());
    }

    // ------------------------------------------------------------------ helpers

    private StudentProfile student() {
        return StudentProfile.builder()
                .id(studentId)
                .organization(Organization.builder().id(organizationId).name("Greenfield").build())
                .branch(Branch.builder().id(branchId).name("Main Campus").build())
                .currentClassSection(ClassSection.builder().id(sectionId).name("SS 3A").build())
                .profilePhotoAssetId(photoAssetId)
                .firstName("Ada")
                .lastName("Lovelace")
                .build();
    }

    private void stubAccess(String permission, ResourceAccess sectionAccess, ResourceAccess studentAccess) {
        when(authorizationService.getAccessibleResourceIds(userId, organizationId, branchId, permission,
                ResourceType.CLASS_SECTION)).thenReturn(sectionAccess);
        when(authorizationService.getAccessibleResourceIds(userId, organizationId, branchId, permission,
                ResourceType.STUDENT)).thenReturn(studentAccess);
    }

    private AssetService.AssetContent stubPhoto() {
        AssetService.AssetContent content =
                new AssetService.AssetContent("photo.png", "image/png", new byte[]{1}, "sha", true);
        when(assetService.studentPhotoContent(photoAssetId, organizationId, branchId)).thenReturn(content);
        return content;
    }

    private void assertNotFound(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode().value()).isEqualTo(404));
    }
}
