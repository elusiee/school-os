package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.service.TeacherScopeService;
import com.empuci.school_mgt_system.modules.identity.dto.request.RoleAssignRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.ResourceScopeRequest;
import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.RolePermission;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceBranchScopeTest {
    @Mock private UserRoleAssignmentRepository assignments;
    @Mock private UserRepository users;
    @Mock private RoleRepository roles;
    @Mock private ClassesRepository classes;
    @Mock private ClassSectionRepository sections;
    @Mock private ParentStudentMappingRepository parentMappings;
    @Mock private BranchRepository branches;
    @Mock private SecurityContextHelper security;
    @Mock private AuthorizationService authorization;
    @Mock private TeacherScopeService teacherScopes;
    @InjectMocks private UserService service;

    private UUID organizationId;
    private UUID actorId;

    @BeforeEach
    void setUp() {
        organizationId = UUID.randomUUID();
        actorId = UUID.randomUUID();
        TenantContext.setOrganizationId(organizationId);
        when(security.getAuthenticatedOrganizationId()).thenReturn(organizationId);
        lenient().when(security.getAuthenticatedUserId()).thenReturn(actorId);
    }

    @Test
    void assigningBuiltInClassTeacherRoleIsRejectedBeforeSaving() {
        UUID userId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        Organization organization = Organization.builder().id(organizationId).build();
        User user = User.builder().id(userId).organization(organization).build();
        Role role = Role.builder()
                .id(roleId)
                .organization(organization)
                .name("CLASS_TEACHER")
                .systemRole(true)
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new AuthenticatedUser(actorId, organizationId, "admin@example.com"),
                        null
                )
        );
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(roles.findById(roleId)).thenReturn(Optional.of(role));

        assertThatThrownBy(() -> service.assignRole(
                userId,
                new RoleAssignRequest(roleId, ScopeType.BRANCH, UUID.randomUUID(), null, List.of())
        ))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(assignments, never()).save(any());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void branchScopedCallerCannotRevokeAnAssignmentFromAnotherBranch() {
        UUID activeBranchId = UUID.randomUUID();
        UUID otherBranchId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        Organization organization = Organization.builder().id(organizationId).build();
        User user = User.builder().id(UUID.randomUUID()).organization(organization).build();
        Branch otherBranch = Branch.builder().id(otherBranchId).organization(organization).build();
        UserRoleAssignment assignment = UserRoleAssignment.builder()
                .id(assignmentId)
                .organization(organization)
                .user(user)
                .branch(otherBranch)
                .scopeType(ScopeType.BRANCH)
                .build();
        BranchContext.setBranchId(activeBranchId);
        when(assignments.findById(assignmentId)).thenReturn(Optional.of(assignment));
        when(authorization.hasOrganizationPermission(actorId, organizationId, null, "ROLE_REVOKE"))
                .thenReturn(false);

        assertThatThrownBy(() -> service.revokeAssignment(user.getId(), assignmentId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(assignments, never()).delete(assignment);
    }

    @Test
    void branchScopedCallerCanRevokeAnAssignmentInTheActiveBranch() {
        UUID branchId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        Organization organization = Organization.builder().id(organizationId).build();
        User user = User.builder().id(UUID.randomUUID()).organization(organization).build();
        Branch branch = Branch.builder().id(branchId).organization(organization).build();
        UserRoleAssignment assignment = UserRoleAssignment.builder()
                .id(assignmentId)
                .organization(organization)
                .user(user)
                .branch(branch)
                .scopeType(ScopeType.BRANCH)
                .build();
        BranchContext.setBranchId(branchId);
        when(assignments.findById(assignmentId)).thenReturn(Optional.of(assignment));
        when(authorization.hasOrganizationPermission(actorId, organizationId, null, "ROLE_REVOKE"))
                .thenReturn(false);
        when(authorization.hasPermission(actorId, organizationId, branchId, "ROLE_REVOKE"))
                .thenReturn(true);

        service.revokeAssignment(user.getId(), assignmentId);

        verify(assignments).delete(assignment);
    }

    @Test
    void organizationScopedCallerCanRevokeAnyRoleAssignment() {
        UUID assignmentId = UUID.randomUUID();
        Organization organization = Organization.builder().id(organizationId).build();
        User user = User.builder().id(UUID.randomUUID()).organization(organization).build();
        Branch branch = Branch.builder().id(UUID.randomUUID()).organization(organization).build();
        UserRoleAssignment assignment = UserRoleAssignment.builder()
                .id(assignmentId)
                .organization(organization)
                .user(user)
                .branch(branch)
                .scopeType(ScopeType.BRANCH)
                .build();
        when(assignments.findById(assignmentId)).thenReturn(Optional.of(assignment));
        when(authorization.hasOrganizationPermission(actorId, organizationId, null, "ROLE_REVOKE"))
                .thenReturn(true);

        service.revokeAssignment(user.getId(), assignmentId);

        verify(assignments).delete(assignment);
        verify(authorization, never()).hasPermission(any(), any(), any(), any());
    }

    @Test
    void branchScopedParentListingDefaultsToTheActiveBranch() {
        UUID activeBranchId = UUID.randomUUID();
        BranchContext.setBranchId(activeBranchId);
        when(authorization.hasOrganizationPermission(actorId, organizationId, null, "PARENT_VIEW"))
                .thenReturn(false);
        when(branches.existsByIdAndOrganizationId(activeBranchId, organizationId)).thenReturn(true);
        when(parentMappings.findDistinctParentsByOrganizationAndBranch(
                eq(organizationId), eq(activeBranchId), any()))
                .thenReturn(Page.empty());

        PageRequest pageable = PageRequest.of(0, 20);
        Page<?> result = service.getParents(null, pageable);

        assertThat(result.getContent()).isEmpty();
        verify(parentMappings).findDistinctParentsByOrganizationAndBranch(
                eq(organizationId), eq(activeBranchId), any());
        verify(users, never()).findParentsByOrganization(any(), any());
    }

    @Test
    void branchScopedParentListingCannotTargetAnotherBranch() {
        UUID activeBranchId = UUID.randomUUID();
        UUID targetBranchId = UUID.randomUUID();
        BranchContext.setBranchId(activeBranchId);
        when(authorization.hasOrganizationPermission(actorId, organizationId, null, "PARENT_VIEW"))
                .thenReturn(false);
        when(branches.existsByIdAndOrganizationId(targetBranchId, organizationId)).thenReturn(true);

        assertThatThrownBy(() -> service.getParents(targetBranchId, PageRequest.of(0, 20)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(parentMappings);
    }

    @Test
    void branchScopedRoleAssignerCannotUseASecondBranchGrantOutsideActiveContext() {
        UUID activeBranchId = UUID.randomUUID();
        UUID targetBranchId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        Organization organization = Organization.builder().id(organizationId).build();
        User actor = User.builder().id(actorId).organization(organization).build();
        User targetUser = User.builder().id(targetUserId).organization(organization).build();
        Branch targetBranch = Branch.builder().id(targetBranchId).organization(organization).build();
        Role role = Role.builder().id(roleId).organization(organization).name("Teacher").build();
        Permission permission = Permission.builder().code("ROLE_ASSIGN").build();
        RolePermission rolePermission = RolePermission.builder().role(role).permission(permission).build();
        role.setRolePermissions(Set.of(rolePermission));
        UserRoleAssignment actorGrant = UserRoleAssignment.builder()
                .user(actor)
                .role(role)
                .organization(organization)
                .branch(targetBranch)
                .scopeType(ScopeType.BRANCH)
                .build();

        BranchContext.setBranchId(activeBranchId);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(actorId, organizationId, "actor@school.test"), null, List.of()));
        when(users.findById(targetUserId)).thenReturn(Optional.of(targetUser));
        when(roles.findById(roleId)).thenReturn(Optional.of(role));
        when(assignments.findByUserIdAndOrganizationId(actorId, organizationId)).thenReturn(List.of(actorGrant));
        when(branches.findById(targetBranchId)).thenReturn(Optional.of(targetBranch));

        RoleAssignRequest request = new RoleAssignRequest(
                roleId, ScopeType.BRANCH, targetBranchId, null, null);
        assertThatThrownBy(() -> service.assignRole(targetUserId, request))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(assignments, never()).save(any());
    }

    @Test
    void schoolOwnerCanAssignBranchRoleAcrossBranchesWithoutARoleGrant() {
        UUID activeBranchId = UUID.randomUUID();
        UUID targetBranchId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        Organization organization = Organization.builder().id(organizationId).build();
        User targetUser = User.builder().id(targetUserId).organization(organization).build();
        Branch targetBranch = Branch.builder().id(targetBranchId).organization(organization).build();
        Role role = Role.builder().id(roleId).organization(organization).name("Teacher").build();

        BranchContext.setBranchId(activeBranchId);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(actorId, organizationId, "owner@school.test"), null, List.of()));
        when(users.findById(targetUserId)).thenReturn(Optional.of(targetUser));
        when(roles.findById(roleId)).thenReturn(Optional.of(role));
        when(authorization.isSchoolOwnerInOrganization(actorId, organizationId)).thenReturn(true);
        when(branches.findById(targetBranchId)).thenReturn(Optional.of(targetBranch));
        when(assignments.existsByUser_IdAndRole_IdAndBranch_Id(targetUserId, roleId, targetBranchId))
                .thenReturn(false);
        when(assignments.existsByUserId(targetUserId)).thenReturn(true);
        when(assignments.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        RoleAssignRequest request = new RoleAssignRequest(
                roleId, ScopeType.BRANCH, targetBranchId, null, List.of());

        UserRoleAssignment saved = service.assignRole(targetUserId, request);

        assertThat(saved.getBranch()).isSameAs(targetBranch);
        assertThat(saved.getScopeType()).isEqualTo(ScopeType.BRANCH);
        verify(assignments).save(any(UserRoleAssignment.class));
    }

    @Test
    void branchScopedRoleAssignerCannotGrantClassResourcesFromAnotherBranch() {
        UUID branchId = UUID.randomUUID();
        UUID otherBranchId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        UUID classId = UUID.randomUUID();
        Organization organization = Organization.builder().id(organizationId).build();
        User actor = User.builder().id(actorId).organization(organization).build();
        User targetUser = User.builder().id(targetUserId).organization(organization).build();
        Branch branch = Branch.builder().id(branchId).organization(organization).build();
        Branch otherBranch = Branch.builder().id(otherBranchId).organization(organization).build();
        Role targetRole = Role.builder().id(roleId).organization(organization).name("Teacher").build();
        Role assignerRole = Role.builder().organization(organization).name("Branch Admin").build();
        Permission permission = Permission.builder().code("ROLE_ASSIGN").build();
        assignerRole.setRolePermissions(Set.of(
                RolePermission.builder().role(assignerRole).permission(permission).build()));
        UserRoleAssignment actorGrant = UserRoleAssignment.builder()
                .user(actor)
                .role(assignerRole)
                .organization(organization)
                .branch(branch)
                .scopeType(ScopeType.BRANCH)
                .build();
        Classes targetClass = mock(Classes.class);
        when(targetClass.getId()).thenReturn(classId);
        when(targetClass.getOrganization()).thenReturn(organization);
        ClassSection foreignSection = ClassSection.builder()
                .organization(organization)
                .branch(otherBranch)
                .build();

        BranchContext.setBranchId(branchId);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthenticatedUser(actorId, organizationId, "actor@school.test"), null, List.of()));
        when(users.findById(targetUserId)).thenReturn(Optional.of(targetUser));
        when(roles.findById(roleId)).thenReturn(Optional.of(targetRole));
        when(assignments.findByUserIdAndOrganizationId(actorId, organizationId)).thenReturn(List.of(actorGrant));
        when(branches.findById(branchId)).thenReturn(Optional.of(branch));
        when(assignments.existsByUser_IdAndRole_IdAndBranch_Id(targetUserId, roleId, branchId)).thenReturn(false);
        when(assignments.existsByUserId(targetUserId)).thenReturn(true);
        when(assignments.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(classes.findById(classId)).thenReturn(Optional.of(targetClass));
        when(sections.findByClassesId(classId)).thenReturn(List.of(foreignSection));

        RoleAssignRequest request = new RoleAssignRequest(
                roleId,
                ScopeType.BRANCH,
                branchId,
                null,
                List.of(new ResourceScopeRequest(
                        com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS, classId)));
        assertThatThrownBy(() -> service.assignRole(targetUserId, request))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }
}
