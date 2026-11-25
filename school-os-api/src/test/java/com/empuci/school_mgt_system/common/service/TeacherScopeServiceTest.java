package com.empuci.school_mgt_system.common.service;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.identity.entity.AssignmentResourceScope;
import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermission;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.AssignmentResourceScopeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TeacherScopeServiceTest {

    @Mock private ClassSectionRepository classSectionRepository;
    @Mock private ClassSectionSubjectRepository classSectionSubjectRepository;
    @Mock private ClassesRepository classesRepository;
    @Mock private SubjectRepository subjectRepository;
    @Mock private UserRoleAssignmentRepository userRoleAssignmentRepository;
    @Mock private AssignmentResourceScopeRepository scopeRepository;

    @InjectMocks private TeacherScopeService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();

    @Test
    void derivesHomeroomAndSubjectTeachingScopesDeduped() {
        UUID sectionA = UUID.randomUUID();
        UUID sectionB = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        UUID subjectA = UUID.randomUUID();
        UUID subjectB = UUID.randomUUID();

        Classes classes = classes(classId, orgId);
        ClassSection homeroom = section(sectionA, orgId, branchId, classes);
        ClassSection taughtSection = section(sectionB, orgId, branchId, classes);

        // Same section appears twice, e.g. a duplicated homeroom row - ids must collapse.
        when(classSectionRepository.findByClassTeacherId(userId))
                .thenReturn(List.of(homeroom, homeroom));
        when(classSectionSubjectRepository.findByTeacherId(userId))
                .thenReturn(List.of(
                        allocation(homeroom, subject(subjectA, orgId)),
                        allocation(taughtSection, subject(subjectB, orgId))));
        when(classesRepository.findByIdAndOrganizationId(classId, orgId)).thenReturn(Optional.of(classes));
        when(subjectRepository.findByIdAndOrganizationId(subjectA, orgId))
                .thenReturn(Optional.of(subject(subjectA, orgId)));
        when(subjectRepository.findByIdAndOrganizationId(subjectB, orgId))
                .thenReturn(Optional.of(subject(subjectB, orgId)));

        Map<ResourceType, Set<UUID>> scopes = service.deriveScopes(userId, orgId, branchId);

        assertThat(scopes.get(ResourceType.CLASS_SECTION)).containsExactlyInAnyOrder(sectionA, sectionB);
        assertThat(scopes.get(ResourceType.CLASS)).containsExactly(classId);
        assertThat(scopes.get(ResourceType.SUBJECT)).containsExactlyInAnyOrder(subjectA, subjectB);
    }

    @Test
    void excludesResourcesFromAnotherOrganizationOrBranch() {
        UUID foreignOrg = UUID.randomUUID();
        UUID foreignBranch = UUID.randomUUID();
        UUID localSection = UUID.randomUUID();
        UUID foreignOrgSection = UUID.randomUUID();
        UUID foreignBranchSection = UUID.randomUUID();
        UUID localSubject = UUID.randomUUID();
        UUID foreignSubject = UUID.randomUUID();
        UUID localClass = UUID.randomUUID();

        Classes localClasses = classes(localClass, orgId);
        Classes foreignClasses = classes(UUID.randomUUID(), foreignOrg);
        ClassSection inScope = section(localSection, orgId, branchId, localClasses);
        ClassSection otherOrg = section(foreignOrgSection, foreignOrg, branchId, foreignClasses);
        ClassSection otherBranch = section(foreignBranchSection, orgId, foreignBranch, localClasses);

        when(classSectionRepository.findByClassTeacherId(userId))
                .thenReturn(List.of(otherOrg, otherBranch));
        when(classSectionSubjectRepository.findByTeacherId(userId))
                .thenReturn(List.of(
                        allocation(otherOrg, subject(localSubject, orgId)),
                        allocation(otherBranch, subject(localSubject, orgId)),
                        allocation(inScope, subject(foreignSubject, foreignOrg))));

        Map<ResourceType, Set<UUID>> scopes = service.deriveScopes(userId, orgId, branchId);

        // The in-scope section reached through a subject allocation is derivable; the subject
        // itself is not, because it belongs to another organization.
        assertThat(scopes.get(ResourceType.CLASS_SECTION)).containsExactly(localSection);
        assertThat(scopes.get(ResourceType.CLASS)).isEmpty();
        assertThat(scopes.get(ResourceType.SUBJECT)).isEmpty();
    }

    @Test
    void syncAddsMissingDerivedScopesAndDoesNotDeleteManualOnes() {
        UUID sectionId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        UUID manualSubjectId = UUID.randomUUID();
        Classes classes = classes(classId, orgId);
        Subject subject = subject(subjectId, orgId);
        ClassSection section = section(sectionId, orgId, branchId, classes);

        when(classSectionRepository.findByClassTeacherId(userId)).thenReturn(List.of(section));
        when(classSectionSubjectRepository.findByTeacherId(userId))
                .thenReturn(List.of(allocation(section, subject)));
        when(classesRepository.findByIdAndOrganizationId(classId, orgId)).thenReturn(Optional.of(classes));
        when(subjectRepository.findByIdAndOrganizationId(subjectId, orgId)).thenReturn(Optional.of(subject));

        UUID eligibleId = UUID.randomUUID();
        UUID noPermissionId = UUID.randomUUID();
        UUID organizationAssignmentId = UUID.randomUUID();
        UUID otherBranchAssignmentId = UUID.randomUUID();

        UserRoleAssignment eligible = assignment(eligibleId, ScopeType.BRANCH, branchId, "STUDENT_VIEW");
        UserRoleAssignment noClassroomPermission =
                assignment(noPermissionId, ScopeType.BRANCH, branchId, "CLASS_SECTION_CREATE");
        UserRoleAssignment organizationAssignment =
                assignment(organizationAssignmentId, ScopeType.ORGANIZATION, null, "STUDENT_VIEW");
        UserRoleAssignment otherBranch =
                assignment(otherBranchAssignmentId, ScopeType.BRANCH, UUID.randomUUID(), "SCORE_VIEW");

        when(userRoleAssignmentRepository.findByUserIdAndOrganizationId(userId, orgId))
                .thenReturn(List.of(eligible, noClassroomPermission, organizationAssignment, otherBranch));

        AssignmentResourceScope manual = scope(eligible, ResourceType.SUBJECT, manualSubjectId);
        AssignmentResourceScope alreadyDerived = scope(eligible, ResourceType.CLASS_SECTION, sectionId);
        when(scopeRepository.findByAssignmentId(eligibleId))
                .thenReturn(List.of(manual, alreadyDerived));

        int added = service.syncScopes(userId, orgId, branchId);

        assertThat(added).isEqualTo(2);
        ArgumentCaptor<AssignmentResourceScope> captor = ArgumentCaptor.forClass(AssignmentResourceScope.class);
        verify(scopeRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(saved -> {
            assertThat(saved.getAssignment().getId()).isEqualTo(eligibleId);
            assertThat(saved.getCreatedAt()).isNotNull();
        });
        assertThat(captor.getAllValues())
                .extracting(AssignmentResourceScope::getResourceType, AssignmentResourceScope::getResourceId)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(ResourceType.CLASS, classId),
                        org.assertj.core.groups.Tuple.tuple(ResourceType.SUBJECT, subjectId));

        verify(scopeRepository, never()).delete(any());
        verify(scopeRepository, never()).deleteAll(any());
        verify(scopeRepository, never()).findByAssignmentId(organizationAssignmentId);
        verify(scopeRepository, never()).findByAssignmentId(noPermissionId);
        verify(scopeRepository, never()).findByAssignmentId(otherBranchAssignmentId);
    }

    @Test
    void syncPrunesStaleDerivedScopesButKeepsManualGrants() {
        UUID sectionId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        UUID staleSectionId = UUID.randomUUID();
        UUID manualSubjectId = UUID.randomUUID();
        Classes classes = classes(classId, orgId);
        ClassSection section = section(sectionId, orgId, branchId, classes);

        when(classSectionRepository.findByClassTeacherId(userId)).thenReturn(List.of(section));
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(List.of());
        when(classesRepository.findByIdAndOrganizationId(classId, orgId)).thenReturn(Optional.of(classes));

        UUID assignmentId = UUID.randomUUID();
        UserRoleAssignment eligible = assignment(assignmentId, ScopeType.BRANCH, branchId, "STUDENT_VIEW");
        when(userRoleAssignmentRepository.findByUserIdAndOrganizationId(userId, orgId))
                .thenReturn(List.of(eligible));

        AssignmentResourceScope staleDerived = scope(eligible, ResourceType.CLASS_SECTION, staleSectionId);
        staleDerived.setSource("DERIVED");
        AssignmentResourceScope manual = scope(eligible, ResourceType.SUBJECT, manualSubjectId);
        manual.setSource("MANUAL");
        when(scopeRepository.findByAssignmentId(assignmentId)).thenReturn(List.of(staleDerived, manual));

        service.syncScopes(userId, orgId, branchId);

        verify(scopeRepository).delete(staleDerived);
        verify(scopeRepository, never()).delete(manual);
        verify(scopeRepository, never()).deleteAll(any());
    }

    @Test
    void syncDoesNothingWithoutAnActiveBranch() {
        assertThat(service.syncScopes(userId, orgId, null)).isZero();
        verify(userRoleAssignmentRepository, never()).findByUserIdAndOrganizationId(any(), any());
        verify(scopeRepository, never()).save(any());
    }

    private Organization org(UUID id) {
        Organization organization = new Organization();
        organization.setId(id);
        return organization;
    }

    private Branch branch(UUID id) {
        Branch value = new Branch();
        value.setId(id);
        return value;
    }

    private Classes classes(UUID id, UUID organizationId) {
        return Classes.builder().id(id).name("JSS 1").organization(org(organizationId)).build();
    }

    private Subject subject(UUID id, UUID organizationId) {
        return Subject.builder().id(id).name("Maths").code("MTH").organization(org(organizationId)).build();
    }

    private ClassSection section(UUID id, UUID organizationId, UUID branchId, Classes classes) {
        return ClassSection.builder()
                .id(id)
                .organization(org(organizationId))
                .branch(branch(branchId))
                .classes(classes)
                .name("A")
                .build();
    }

    private ClassSectionSubject allocation(ClassSection section, Subject subject) {
        return ClassSectionSubject.builder()
                .id(UUID.randomUUID())
                .classSection(section)
                .subject(subject)
                .teacher(User.builder().id(userId).build())
                .build();
    }

    private UserRoleAssignment assignment(UUID id, ScopeType scopeType, UUID branchId, String... codes) {
        Set<RolePermission> permissions = new HashSet<>();
        for (String code : codes) {
            Permission permission = Permission.builder().code(code).build();
            permissions.add(RolePermission.builder().permission(permission).build());
        }
        Role role = Role.builder().id(UUID.randomUUID()).rolePermissions(permissions).build();
        return UserRoleAssignment.builder()
                .id(id)
                .role(role)
                .scopeType(scopeType)
                .branch(branchId == null ? null : branch(branchId))
                .organization(org(orgId))
                .build();
    }

    private AssignmentResourceScope scope(UserRoleAssignment assignment, ResourceType type, UUID resourceId) {
        return AssignmentResourceScope.builder()
                .id(UUID.randomUUID())
                .assignment(assignment)
                .resourceType(type)
                .resourceId(resourceId)
                .createdAt(java.time.Instant.now())
                .build();
    }

}
