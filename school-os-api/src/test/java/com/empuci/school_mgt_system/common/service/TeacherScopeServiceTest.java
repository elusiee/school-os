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
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermission;
import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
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

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TeacherScopeServiceTest {

    @Mock ClassSectionRepository classSectionRepository;
    @Mock ClassSectionSubjectRepository classSectionSubjectRepository;
    @Mock ClassesRepository classesRepository;
    @Mock SubjectRepository subjectRepository;
    @Mock UserRoleAssignmentRepository userRoleAssignmentRepository;
    @Mock AssignmentResourceScopeRepository assignmentResourceScopeRepository;

    @InjectMocks TeacherScopeService service;

    @Test
    void syncScopesPreservesManualScopesAndRemovesOnlyStaleDerivedScopes() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        UUID staleSectionId = UUID.randomUUID();

        Organization org = mock(Organization.class);
        when(org.getId()).thenReturn(orgId);
        Branch branch = mock(Branch.class);
        when(branch.getId()).thenReturn(branchId);
        Classes cls = mock(Classes.class);
        when(cls.getId()).thenReturn(classId);
        ClassSection section = mock(ClassSection.class);
        when(section.getId()).thenReturn(sectionId);
        when(section.getOrganization()).thenReturn(org);
        when(section.getBranch()).thenReturn(branch);
        when(section.getClasses()).thenReturn(cls);

        when(classSectionRepository.findByClassTeacherId(userId)).thenReturn(List.of(section));
        when(classSectionSubjectRepository.findByTeacherId(userId)).thenReturn(List.of());
        when(classesRepository.findByIdAndOrganizationId(classId, orgId)).thenReturn(Optional.of(cls));

        UserRoleAssignment assignment = mock(UserRoleAssignment.class);
        when(assignment.getId()).thenReturn(UUID.randomUUID());
        when(assignment.getScopeType()).thenReturn(ScopeType.BRANCH);
        when(assignment.getBranchId()).thenReturn(branchId);

        Role role = mock(Role.class);
        Permission perm = mock(Permission.class);
        when(perm.getCode()).thenReturn("STUDENT_VIEW");
        RolePermission rp = mock(RolePermission.class);
        when(rp.getPermission()).thenReturn(perm);
        when(role.getRolePermissions()).thenReturn(Set.of(rp));
        when(assignment.getRole()).thenReturn(role);

        AssignmentResourceScope manual = AssignmentResourceScope.builder()
                .id(UUID.randomUUID())
                .assignment(assignment)
                .resourceType(ResourceType.CLASS_SECTION)
                .resourceId(sectionId)
                .source("MANUAL")
                .build();
        AssignmentResourceScope staleDerived = AssignmentResourceScope.builder()
                .id(UUID.randomUUID())
                .assignment(assignment)
                .resourceType(ResourceType.CLASS_SECTION)
                .resourceId(staleSectionId)
                .source("DERIVED")
                .build();

        when(userRoleAssignmentRepository.findByUserIdAndOrganizationId(userId, orgId))
                .thenReturn(List.of(assignment));
        when(assignmentResourceScopeRepository.findByAssignmentId(assignment.getId()))
                .thenReturn(List.of(manual, staleDerived));
        when(assignmentResourceScopeRepository.save(any(AssignmentResourceScope.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        int added = service.syncScopes(userId, orgId, branchId);

        // MANUAL scope preserved (never deleted)
        verify(assignmentResourceScopeRepository, never()).delete(manual);
        // stale DERIVED scope removed
        verify(assignmentResourceScopeRepository).delete(staleDerived);
        // class scope added because it was missing (section scope already existed as MANUAL)
        ArgumentCaptor<AssignmentResourceScope> captor = ArgumentCaptor.forClass(AssignmentResourceScope.class);
        verify(assignmentResourceScopeRepository, atLeastOnce()).save(captor.capture());
        assertThat(captor.getAllValues())
                .anyMatch(s -> s.getResourceType() == ResourceType.CLASS && classId.equals(s.getResourceId()) && "DERIVED".equals(s.getSource()));
        assertThat(added).isGreaterThanOrEqualTo(1);
    }
}
