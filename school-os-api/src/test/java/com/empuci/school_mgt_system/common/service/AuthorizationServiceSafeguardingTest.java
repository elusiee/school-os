package com.empuci.school_mgt_system.common.service;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.modulesettings.ModuleActivationService;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermission;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.repository.AssignmentResourceScopeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.PermissionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthorizationServiceSafeguardingTest {

    private final UserRoleAssignmentRepository assignments = mock(UserRoleAssignmentRepository.class);
    private final AssignmentResourceScopeRepository scopes = mock(AssignmentResourceScopeRepository.class);
    private final ClassSectionRepository sections = mock(ClassSectionRepository.class);
    private final StudentProfileRepository students = mock(StudentProfileRepository.class);
    private final PermissionRepository permissions = mock(PermissionRepository.class);
    private final AuthorizationService auth = new AuthorizationService(
            assignments, scopes, sections, students, permissions);

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void schoolOwnerCannotBypassSafeguardingDietaryDocsOverridesOrTripActions() {
        UUID ownerId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID resourceId = UUID.randomUUID();
        when(assignments.existsActiveSchoolOwner(ownerId, orgId)).thenReturn(true);
        when(assignments.findEffectiveAssignments(ownerId, orgId, branchId)).thenReturn(List.of());
        when(permissions.findAll()).thenReturn(List.of(
                Permission.builder().code("HOSTEL_FACILITY_VIEW").build(),
                Permission.builder().code("HOSTEL_WELFARE_VIEW").build(),
                Permission.builder().code("HOSTEL_WELFARE_ATTACHMENT_VIEW").build(),
                Permission.builder().code("HOSTEL_DIETARY_VIEW").build(),
                Permission.builder().code("TRANSPORT_STAFF_DOC_VIEW").build(),
                Permission.builder().code("TRANSPORT_PASSENGER_OVERRIDE").build(),
                Permission.builder().code("TRANSPORT_TRIP_EMERGENCY_CLOSE").build(),
                Permission.builder().code("TRANSPORT_PASSENGER_SCAN").build(),
                Permission.builder().code("TRANSPORT_TRIP_OPERATE").build(),
                Permission.builder().code("TRANSPORT_TELEMETRY_SUBMIT").build()
        ));

        Set<String> effective = auth.getUserPermissions(ownerId, orgId, branchId);
        assertThat(effective).containsExactly("HOSTEL_FACILITY_VIEW");

        for (String restricted : List.of(
                "HOSTEL_WELFARE_VIEW",
                "HOSTEL_WELFARE_ATTACHMENT_VIEW",
                "HOSTEL_DIETARY_VIEW",
                "TRANSPORT_STAFF_DOC_VIEW",
                "TRANSPORT_PASSENGER_OVERRIDE",
                "TRANSPORT_TRIP_EMERGENCY_CLOSE",
                "TRANSPORT_PASSENGER_SCAN",
                "TRANSPORT_TRIP_OPERATE",
                "TRANSPORT_TELEMETRY_SUBMIT")) {
            assertThat(auth.hasPermission(ownerId, orgId, branchId, restricted)).isFalse();
            assertThat(auth.hasOrganizationPermission(ownerId, orgId, branchId, restricted)).isFalse();
            assertThat(auth.hasResourceAccess(ownerId, orgId, branchId, restricted, ResourceType.HOSTEL_BUILDING, resourceId)).isFalse();
            assertThat(auth.hasAssignmentResourceAccess(ownerId, orgId, branchId, restricted, ResourceType.TRANSPORT_TRIP, resourceId)).isFalse();
        }
    }

    @Test
    void schoolOwnerWithExplicitSafeguardingRoleReceivesThatPermission() {
        UUID ownerId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        Permission welfareView = Permission.builder().code("HOSTEL_WELFARE_VIEW").build();
        Role safeguardingRole = Role.builder()
                .name("SAFEGUARDING_OFFICER")
                .systemRole(false)
                .rolePermissions(Set.of(RolePermission.builder().permission(welfareView).build()))
                .build();
        UserRoleAssignment assignment = UserRoleAssignment.builder().role(safeguardingRole).build();

        when(assignments.existsActiveSchoolOwner(ownerId, orgId)).thenReturn(true);
        when(assignments.findEffectiveAssignments(ownerId, orgId, branchId)).thenReturn(List.of(assignment));
        when(permissions.findAll()).thenReturn(List.of(welfareView));

        assertThat(auth.getUserPermissions(ownerId, orgId, branchId)).contains("HOSTEL_WELFARE_VIEW");
        assertThat(auth.hasPermission(ownerId, orgId, branchId, "HOSTEL_WELFARE_VIEW")).isTrue();
    }

    @Test
    void operationalAccessEvaluatorBlocksDeactivatedUserAndMissingAssignment() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        SecurityContextHelper security = mock(SecurityContextHelper.class);
        UserRepository users = mock(UserRepository.class);
        ModuleActivationService modules = mock(ModuleActivationService.class);
        OperationalAccessEvaluator evaluator = new OperationalAccessEvaluator(security, users, auth, modules);

        TenantContext.setOrganizationId(orgId);
        when(security.getAuthenticatedUser()).thenReturn(new AuthenticatedUser(userId, orgId, "driver@school.test"));
        when(users.findByIdAndOrganizationId(userId, orgId))
                .thenReturn(Optional.of(User.builder().id(userId).isActive(false).isArchived(false).build()));

        assertThatThrownBy(() -> evaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_PASSENGER_SCAN",
                ResourceType.TRANSPORT_TRIP, UUID.randomUUID(), true))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("deactivated");

        when(users.findByIdAndOrganizationId(userId, orgId))
                .thenReturn(Optional.of(User.builder().id(userId).isActive(true).isArchived(false).build()));
        assertThatThrownBy(() -> evaluator.requireOperationalWrite(
                orgId, branchId, ManagedModule.TRANSPORTATION, "TRANSPORT_PASSENGER_SCAN",
                ResourceType.TRANSPORT_TRIP, UUID.randomUUID(), false))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("active assignment");
    }
}
