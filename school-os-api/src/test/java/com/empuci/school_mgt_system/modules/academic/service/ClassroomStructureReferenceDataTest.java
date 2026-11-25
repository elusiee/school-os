package com.empuci.school_mgt_system.modules.academic.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.TeacherScopeService;
import com.empuci.school_mgt_system.modules.academic.dto.request.ClassSectionSubjectMapRequest;
import com.empuci.school_mgt_system.modules.academic.dto.response.ClassesResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.SubjectResponse;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClassroomStructureReferenceDataTest {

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

    @BeforeEach
    void setUp() {
        TenantContext.setOrganizationId(orgId);
        TenantContext.setUserId(userId);
        BranchContext.setBranchId(branchId);
        when(securityHelper.getAuthenticatedUserId()).thenReturn(userId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void listClassesUsesStrictResourceAccessInsteadOfCatalogFallback() {
        UUID assigned = UUID.randomUUID();
        UUID unassigned = UUID.randomUUID();
        UUID archived = UUID.randomUUID();
        Classes assignedClass = classes(assigned, true);
        Classes unassignedClass = classes(unassigned, true);
        Classes archivedClass = classes(archived, false);

        when(classesRepository.findByOrganizationIdOrderBySequenceAsc(orgId))
                .thenReturn(List.of(assignedClass, unassignedClass, archivedClass));
        when(authorizationService.hasResourceAccess(userId, orgId, branchId,
                "CLASS_VIEW", ResourceType.CLASS, assigned)).thenReturn(true);
        when(authorizationService.hasResourceAccess(userId, orgId, branchId,
                "CLASS_VIEW", ResourceType.CLASS, unassigned)).thenReturn(false);
        // The archived class is viewable but not manageable, so even includeArchived must hide it.
        when(authorizationService.hasResourceAccess(userId, orgId, branchId,
                "CLASS_VIEW", ResourceType.CLASS, archived)).thenReturn(true);
        when(authorizationService.hasResourceAccess(userId, orgId, branchId,
                "CLASS_UPDATE", ResourceType.CLASS, archived)).thenReturn(false);

        List<ClassesResponse> visible = service.listClasses(true);

        assertThat(visible).extracting(ClassesResponse::id).containsExactly(assigned);
        verify(authorizationService).hasResourceAccess(userId, orgId, branchId,
                "CLASS_VIEW", ResourceType.CLASS, assigned);
        verify(authorizationService, never()).hasCatalogAccess(any(), any(), any(), any(), any(), any());
    }

    @Test
    void listSubjectsUsesStrictResourceAccessInsteadOfCatalogFallback() {
        UUID assigned = UUID.randomUUID();
        UUID unassigned = UUID.randomUUID();
        Subject assignedSubject = subject(assigned, true);
        Subject unassignedSubject = subject(unassigned, true);

        when(subjectRepository.findByOrganizationId(orgId))
                .thenReturn(List.of(assignedSubject, unassignedSubject));
        when(authorizationService.hasResourceAccess(userId, orgId, branchId,
                "SUBJECT_VIEW", ResourceType.SUBJECT, assigned)).thenReturn(true);
        when(authorizationService.hasResourceAccess(userId, orgId, branchId,
                "SUBJECT_VIEW", ResourceType.SUBJECT, unassigned)).thenReturn(false);

        List<SubjectResponse> visible = service.listSubjects();

        assertThat(visible).extracting(SubjectResponse::id).containsExactly(assigned);
        verify(authorizationService).hasResourceAccess(userId, orgId, branchId,
                "SUBJECT_VIEW", ResourceType.SUBJECT, assigned);
        verify(authorizationService, never()).hasCatalogAccess(any(), any(), any(), any(), any(), any());
    }

    @Test
    void assignSubjectTeacherSyncsScopesForBothTheNewAndPreviousTeacher() {
        UUID sectionId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        UUID previousTeacherId = UUID.randomUUID();
        UUID newTeacherId = UUID.randomUUID();

        ClassSection section = ClassSection.builder().id(sectionId).name("1A").build();
        Subject subject = subject(subjectId, true);
        User previousTeacher = User.builder().id(previousTeacherId).build();
        User newTeacher = User.builder().id(newTeacherId).firstName("Ada").lastName("Lovelace").build();

        ClassSectionSubject existing = ClassSectionSubject.builder()
                .id(UUID.randomUUID())
                .classSection(section)
                .subject(subject)
                .teacher(previousTeacher)
                .build();

        when(classSectionRepository.findByIdAndBranchId(sectionId, branchId)).thenReturn(Optional.of(section));
        when(authorizationService.hasResourceAccess(userId, orgId, branchId,
                "CURRICULUM_MANAGE", ResourceType.CLASS_SECTION, sectionId)).thenReturn(true);
        when(cssRepository.findByClassSectionIdAndSubjectId(sectionId, subjectId))
                .thenReturn(Optional.of(existing));
        when(userRepository.findByOrganizationIdAndId(orgId, newTeacherId)).thenReturn(Optional.of(newTeacher));
        when(cssRepository.save(existing)).thenReturn(existing);

        service.assignSubjectTeacher(sectionId, new ClassSectionSubjectMapRequest(subjectId, newTeacherId));

        verify(teacherScopeService).syncScopes(previousTeacherId, orgId, branchId);
        verify(teacherScopeService).syncScopes(newTeacherId, orgId, branchId);
    }

    private Organization org() {
        Organization organization = new Organization();
        organization.setId(orgId);
        return organization;
    }

    private Branch branch() {
        Branch value = new Branch();
        value.setId(branchId);
        return value;
    }

    private Classes classes(UUID id, boolean active) {
        return Classes.builder().id(id).name("JSS 1").isActive(active).organization(org()).build();
    }

    private Subject subject(UUID id, boolean active) {
        return Subject.builder().id(id).name("Maths").code("MTH").isActive(active).organization(org()).build();
    }
}
