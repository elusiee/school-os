package com.empuci.school_mgt_system;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.entity.AssignmentResourceScope;
import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermission;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.repository.AssignmentResourceScopeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthorizationServiceIsolationTest {

    private final UserRoleAssignmentRepository assignmentRepository = mock(UserRoleAssignmentRepository.class);
    private final AssignmentResourceScopeRepository scopeRepository = mock(AssignmentResourceScopeRepository.class);
    private final AuthorizationService authorizationService =
            new AuthorizationService(assignmentRepository, scopeRepository);

    @Test
    void doesNotExposeSchoolAResourceWhenTheRequestIsScopedToSchoolB() {
        UUID userId = UUID.randomUUID();
        UUID schoolA = UUID.randomUUID();
        UUID schoolB = UUID.randomUUID();
        UUID branchA = UUID.randomUUID();
        UUID sectionA = UUID.randomUUID();

        Permission permission = mock(Permission.class);
        when(permission.getCode()).thenReturn("STUDENT_VIEW");

        RolePermission rolePermission = mock(RolePermission.class);
        when(rolePermission.getPermission()).thenReturn(permission);

        Role role = mock(Role.class);
        when(role.getRolePermissions()).thenReturn(Set.of(rolePermission));

        UserRoleAssignment assignment = mock(UserRoleAssignment.class);
        when(assignment.getId()).thenReturn(UUID.randomUUID());
        when(assignment.getRole()).thenReturn(role);

        AssignmentResourceScope sectionScope = mock(AssignmentResourceScope.class);
        when(sectionScope.getAssignment()).thenReturn(assignment);
        when(sectionScope.getResourceType()).thenReturn(ResourceType.CLASS_SECTION);
        when(sectionScope.getResourceId()).thenReturn(sectionA);

        when(assignmentRepository.hasUnrestrictedAccess(userId, schoolA, branchA, "STUDENT_VIEW"))
                .thenReturn(false);
        when(assignmentRepository.hasUnrestrictedAccess(userId, schoolB, branchA, "STUDENT_VIEW"))
                .thenReturn(false);
        when(scopeRepository.findAccessibleResourceIds(userId, schoolA, branchA, "STUDENT_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(List.of(sectionA));
        when(scopeRepository.findAccessibleResourceIds(userId, schoolB, branchA, "STUDENT_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(List.of());

        var schoolAAccess = authorizationService.getAccessibleResourceIds(
                userId, schoolA, branchA, "STUDENT_VIEW", ResourceType.CLASS_SECTION);
        var schoolBAccess = authorizationService.getAccessibleResourceIds(
                userId, schoolB, branchA, "STUDENT_VIEW", ResourceType.CLASS_SECTION);

        assertThat(schoolAAccess.unrestricted()).isFalse();
        assertThat(schoolAAccess.resourceIds()).containsExactly(sectionA);
        assertThat(schoolBAccess.unrestricted()).isFalse();
        assertThat(schoolBAccess.resourceIds()).isEmpty();
        assertThat(authorizationService.hasResourceAccess(
                userId, schoolB, branchA, "STUDENT_VIEW", ResourceType.CLASS_SECTION, sectionA
        )).isFalse();
    }
}
