package com.empuci.school_mgt_system;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.repository.AssignmentResourceScopeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.PermissionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthorizationServiceSchoolOwnerTest {

    private final UserRoleAssignmentRepository assignments = mock(UserRoleAssignmentRepository.class);
    private final AssignmentResourceScopeRepository resourceScopes =
            mock(AssignmentResourceScopeRepository.class);
    private final ClassSectionRepository classSections = mock(ClassSectionRepository.class);
    private final StudentProfileRepository students = mock(StudentProfileRepository.class);
    private final PermissionRepository permissions = mock(PermissionRepository.class);
    private final AuthorizationService authorization = new AuthorizationService(
            assignments, resourceScopes, classSections, students, permissions);

    @Test
    void schoolOwnerGetsCatalogPermissionsAndUnrestrictedResourceAccessOnlyInOwnOrganization() {
        UUID userId = UUID.randomUUID();
        UUID ownOrganizationId = UUID.randomUUID();
        UUID foreignOrganizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        when(assignments.existsActiveSchoolOwner(userId, ownOrganizationId)).thenReturn(true);
        when(assignments.existsActiveSchoolOwner(userId, foreignOrganizationId)).thenReturn(false);
        when(permissions.findAll()).thenReturn(List.of(
                Permission.builder().code("SCHOOL_SETTINGS_UPDATE").build(),
                Permission.builder().code("ASSESSMENT_DEVICE_MANAGE").build(),
                Permission.builder().code("PARENT_PORTAL_VIEW").build()));

        var ownerPermissions = authorization.getUserPermissions(userId, ownOrganizationId, branchId);
        assertThat(ownerPermissions)
                .containsExactlyInAnyOrder("SCHOOL_SETTINGS_UPDATE", "ASSESSMENT_DEVICE_MANAGE");
        assertThat(ownerPermissions).doesNotContain("PARENT_PORTAL_VIEW");
        assertThat(authorization.hasPermission(
                userId, ownOrganizationId, branchId, "ASSESSMENT_DEVICE_MANAGE")).isTrue();
        assertThat(authorization.hasOrganizationPermission(
                userId, ownOrganizationId, branchId, "SCHOOL_SETTINGS_UPDATE")).isTrue();
        assertThat(authorization.hasResourceAccess(
                userId, ownOrganizationId, branchId, "STUDENT_UPDATE",
                ResourceType.STUDENT, studentId)).isTrue();
        assertThat(authorization.hasPermission(
                userId, ownOrganizationId, branchId, "PARENT_PORTAL_VIEW")).isFalse();
        assertThat(authorization.hasOrganizationPermission(
                userId, ownOrganizationId, branchId, "PARENT_PORTAL_VIEW")).isFalse();
        assertThat(authorization.hasResourceAccess(
                userId, ownOrganizationId, branchId, "PARENT_PORTAL_VIEW",
                ResourceType.STUDENT, studentId)).isFalse();

        assertThat(authorization.hasPermission(
                userId, foreignOrganizationId, branchId, "ASSESSMENT_DEVICE_MANAGE")).isFalse();
        var foreignAccess = authorization.getAccessibleResourceIds(
                userId, foreignOrganizationId, branchId, "STUDENT_UPDATE", ResourceType.STUDENT);
        assertThat(foreignAccess.unrestricted()).isFalse();
        assertThat(foreignAccess.resourceIds()).isEmpty();
    }
}
