package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.TeacherScopeService;
import com.empuci.school_mgt_system.modules.academic.dto.request.ClassSectionCreateRequest;
import com.empuci.school_mgt_system.modules.academic.dto.request.ClassSectionPatchRequest;
import com.empuci.school_mgt_system.modules.academic.dto.response.ClassSectionResponse;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Class Teacher appointment lifecycle on ClassroomStructureService.
 *
 * <p>An appointment lives in class_sections.class_teacher_id. Creating, replacing, clearing, or
 * archiving it reconciles legacy DERIVED scopes without changing subject allocations. Access follows
 * live from AuthorizationService.
 *
 * <p>These are mock-based unit tests. They do NOT prove database transaction rollback; that needs a
 * database-backed integration test and is tracked as a known gap.
 */
@ExtendWith(MockitoExtension.class)
class ClassSectionAppointmentLifecycleTest {

    @Mock private ClassesRepository classesRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private ClassSectionRepository classSectionRepository;
    @Mock private ClassSectionSubjectRepository cssRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private UserRepository userRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private AcademicSessionRepository academicSessionRepository;
    @Mock private AuthorizationService authorizationService;
    @Mock private TeacherScopeService teacherScopeService;
    @Mock private SecurityContextHelper securityHelper;
    @Mock private AuditService audit;

    @InjectMocks private ClassroomStructureService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID sectionId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        TenantContext.setOrganizationId(orgId);
        TenantContext.setUserId(userId);
        BranchContext.setBranchId(branchId);
        lenient().when(securityHelper.getAuthenticatedUserId()).thenReturn(userId);
        lenient().when(classSectionRepository.save(any(ClassSection.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
    }

    // ------------------------------------------------------------------ create

    @Test
    void createSectionWithClassTeacherStoresAppointmentAndReconcilesScopes() {
        User teacher = user("Ada");
        stubCreateDependencies(teacher);

        ClassSectionResponse response = service.createSection(
                new ClassSectionCreateRequest(UUID.randomUUID(), UUID.randomUUID(), "SS 3A", teacher.getId(), 40));

        ArgumentCaptor<ClassSection> saved = ArgumentCaptor.forClass(ClassSection.class);
        verify(classSectionRepository).save(saved.capture());
        assertThat(saved.getValue().getClassTeacher()).isSameAs(teacher);
        assertThat(response.classTeacherId()).isEqualTo(teacher.getId());
        verify(teacherScopeService).syncScopes(teacher.getId(), orgId, branchId);
        verifyNoInteractions(cssRepository);
    }

    @Test
    void createSectionWithoutClassTeacherLooksUpNoUserAndStoresNoAppointment() {
        stubCreateDependencies(null);

        ClassSectionResponse response = service.createSection(
                new ClassSectionCreateRequest(UUID.randomUUID(), UUID.randomUUID(), "SS 3B", null, 40));

        ArgumentCaptor<ClassSection> saved = ArgumentCaptor.forClass(ClassSection.class);
        verify(classSectionRepository).save(saved.capture());
        assertThat(saved.getValue().getClassTeacher()).isNull();
        assertThat(response.classTeacherId()).isNull();
        verify(userRepository, never()).findByOrganizationIdAndId(any(), any());
        verifyNoInteractions(teacherScopeService);
    }

    // ------------------------------------------------------------------ patch

    @Test
    void appointingATeacherToAnExistingSectionReconcilesScopesWithoutChangingAllocations() {
        User teacher = user("Ada");
        ClassSection section = existingSection(null);
        stubPatchDependencies(section);
        lenient().when(userRepository.findByOrganizationIdAndId(orgId, teacher.getId()))
                .thenReturn(Optional.of(teacher));

        service.patchSection(sectionId, new ClassSectionPatchRequest(null, teacher.getId(), null, null, null));

        assertThat(section.getClassTeacher()).isSameAs(teacher);
        verify(teacherScopeService).syncScopes(teacher.getId(), orgId, branchId);
        verifyNoInteractions(cssRepository);
    }

    @Test
    void replacingTheAppointeeRemovesTheFormerAppointeeFromTheSection() {
        User former = user("Ada");
        User replacement = user("Grace");
        ClassSection section = existingSection(former);
        stubPatchDependencies(section);
        lenient().when(userRepository.findByOrganizationIdAndId(orgId, replacement.getId()))
                .thenReturn(Optional.of(replacement));

        ClassSectionResponse response = service.patchSection(sectionId,
                new ClassSectionPatchRequest(null, replacement.getId(), null, null, null));

        // Authorization follows the current appointment, while syncScopes removes any legacy
        // DERIVED rows that were created from the former appointment.
        assertThat(section.getClassTeacher()).isSameAs(replacement);
        assertThat(section.getClassTeacher()).isNotSameAs(former);
        assertThat(response.classTeacherId()).isEqualTo(replacement.getId());
        verify(teacherScopeService).syncScopes(former.getId(), orgId, branchId);
        verify(teacherScopeService).syncScopes(replacement.getId(), orgId, branchId);
        verifyNoInteractions(cssRepository);
    }

    @Test
    void clearingTheAppointmentRemovesTheClassTeacher() {
        User former = user("Ada");
        ClassSection section = existingSection(former);
        stubPatchDependencies(section);

        ClassSectionResponse response = service.patchSection(sectionId,
                new ClassSectionPatchRequest(null, null, true, null, null));

        assertThat(section.getClassTeacher()).isNull();
        assertThat(response.classTeacherId()).isNull();
        verify(teacherScopeService).syncScopes(former.getId(), orgId, branchId);
        verifyNoInteractions(cssRepository);
    }

    @Test
    void omittingAppointmentFieldsLeavesTheExistingAppointmentUnchanged() {
        User current = user("Ada");
        ClassSection section = existingSection(current);
        stubPatchDependencies(section);

        service.patchSection(sectionId, new ClassSectionPatchRequest("SS 3A Gold", null, null, 35, null));

        assertThat(section.getClassTeacher()).isSameAs(current);
        assertThat(section.getName()).isEqualTo("SS 3A Gold");
        assertThat(section.getCapacity()).isEqualTo(35);
        verify(userRepository, never()).findByOrganizationIdAndId(any(), any());
        verifyNoInteractions(teacherScopeService, cssRepository);
    }

    @Test
    void clearFalseWithNoTeacherIdAlsoLeavesTheAppointmentUnchanged() {
        User current = user("Ada");
        ClassSection section = existingSection(current);
        stubPatchDependencies(section);

        service.patchSection(sectionId, new ClassSectionPatchRequest(null, null, false, null, null));

        assertThat(section.getClassTeacher()).isSameAs(current);
    }

    @Test
    void reassertingTheCurrentAppointeeIsANoOp() {
        User current = user("Ada");
        ClassSection section = existingSection(current);
        stubPatchDependencies(section);

        service.patchSection(sectionId, new ClassSectionPatchRequest(null, current.getId(), null, null, null));

        assertThat(section.getClassTeacher()).isSameAs(current);
        verify(userRepository, never()).findByOrganizationIdAndId(any(), any());
        verifyNoInteractions(teacherScopeService);
    }

    @Test
    void supplyingBothAnAppointeeAndClearIsRejectedAndChangesNothing() {
        User current = user("Ada");
        ClassSection section = existingSection(current);
        stubPatchDependencies(section);

        assertThatThrownBy(() -> service.patchSection(sectionId,
                new ClassSectionPatchRequest(null, UUID.randomUUID(), true, null, null)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(section.getClassTeacher()).isSameAs(current);
        verify(classSectionRepository, never()).save(any());
        verifyNoInteractions(teacherScopeService);
    }

    @Test
    void appointingAnUnknownUserFailsBeforeSavingAnything() {
        User current = user("Ada");
        ClassSection section = existingSection(current);
        stubPatchDependencies(section);
        UUID unknown = UUID.randomUUID();
        lenient().when(userRepository.findByOrganizationIdAndId(orgId, unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.patchSection(sectionId,
                new ClassSectionPatchRequest(null, unknown, null, null, null)))
                .isInstanceOf(RuntimeException.class);

        verify(classSectionRepository, never()).save(any());
        verifyNoInteractions(teacherScopeService);
    }

    @Test
    void archivingASectionReconcilesTheFormerAppointeesDerivedScopes() {
        User teacher = user("Ada");
        ClassSection section = existingSection(teacher);
        stubPatchDependencies(section);
        User actor = User.builder().id(userId)
                .organization(Organization.builder().id(orgId).build())
                .build();
        lenient().when(userRepository.findById(userId)).thenReturn(Optional.of(actor));

        service.archiveSection(sectionId);

        assertThat(section.getIsActive()).isFalse();
        verify(teacherScopeService).syncScopes(teacher.getId(), orgId, branchId);
    }

    // ------------------------------------------------------------------ helpers

    private User user(String firstName) {
        return User.builder().id(UUID.randomUUID()).firstName(firstName).lastName("Teacher").build();
    }

    private ClassSection existingSection(User classTeacher) {
        return ClassSection.builder()
                .id(sectionId)
                .name("SS 3A")
                .capacity(40)
                .isActive(true)
                .classTeacher(classTeacher)
                .build();
    }

    private void stubPatchDependencies(ClassSection section) {
        lenient().when(classSectionRepository.findByIdAndBranchId(sectionId, branchId))
                .thenReturn(Optional.of(section));
        lenient().when(authorizationService.hasResourceAccess(userId, orgId, branchId,
                "CLASS_SECTION_UPDATE", ResourceType.CLASS_SECTION, sectionId)).thenReturn(true);
        lenient().when(authorizationService.hasResourceAccess(userId, orgId, branchId,
                "CLASS_SECTION_DELETE", ResourceType.CLASS_SECTION, sectionId)).thenReturn(true);
    }

    private void stubCreateDependencies(User teacher) {
        Organization organization = new Organization();
        organization.setId(orgId);
        Branch branch = mock(Branch.class);
        lenient().when(branch.getOrganization()).thenReturn(organization);
        Classes classes = Classes.builder().id(UUID.randomUUID()).name("SS 3").build();
        AcademicSession session = AcademicSession.builder().id(UUID.randomUUID()).name("2026/2027").build();

        lenient().when(authorizationService.getAccessibleResourceIds(userId, orgId, branchId,
                "CLASS_SECTION_CREATE", ResourceType.CLASS_SECTION)).thenReturn(new ResourceAccess(true, Set.of()));
        lenient().when(classesRepository.findByIdAndOrganizationId(any(), any())).thenReturn(Optional.of(classes));
        lenient().when(branchRepository.findByIdAndOrganizationId(branchId, orgId)).thenReturn(Optional.of(branch));
        lenient().when(academicSessionRepository.findByIdAndOrganizationId(any(), any()))
                .thenReturn(Optional.of(session));
        if (teacher != null) {
            lenient().when(userRepository.findByOrganizationIdAndId(orgId, teacher.getId()))
                    .thenReturn(Optional.of(teacher));
        }
    }
}
