package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import com.empuci.school_mgt_system.modules.identity.repository.*;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.TrialProvisioningService;
import com.empuci.school_mgt_system.security.JwtService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthServiceSelfAssignParentTest {
    private final UserRepository userRepository = mock(UserRepository.class);
    private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final PasswordResetTokenRepository tokenRepository = mock(PasswordResetTokenRepository.class);
    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final UserRoleAssignmentRepository assignmentRepository = mock(UserRoleAssignmentRepository.class);
    private final PermissionRepository permissionRepository = mock(PermissionRepository.class);
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final RoleProvisioningService roleProvisioningService = mock(RoleProvisioningService.class);
    private final AssignmentResourceScopeRepository assignmentResourceScopeRepository = mock(AssignmentResourceScopeRepository.class);
    private final TwoFactorAuthService twoFactorAuthService = mock(TwoFactorAuthService.class);
    private final PortalUrlBuilder portalUrlBuilder = mock(PortalUrlBuilder.class);
    private final EmailVerificationTokenRepository emailVerificationTokenRepository = mock(EmailVerificationTokenRepository.class);
    private final PlatformThemeService platformThemeService = mock(PlatformThemeService.class);
    private final SecurityContextHelper securityContextHelper = mock(SecurityContextHelper.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final TrialProvisioningService trialProvisioningService = mock(TrialProvisioningService.class);
    private final PlanRepository planRepository = mock(PlanRepository.class);

    private AuthService authService;

    private final UUID userId = UUID.randomUUID();
    private final UUID orgId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository, refreshTokenRepository, passwordEncoder, jwtService, tokenRepository,
                organizationRepository, notificationService, assignmentRepository, permissionRepository,
                roleRepository, roleProvisioningService, assignmentResourceScopeRepository, twoFactorAuthService, portalUrlBuilder,
                emailVerificationTokenRepository, platformThemeService, securityContextHelper,
                authorizationService, trialProvisioningService, planRepository
        );
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(securityContextHelper.getAuthenticatedOrganizationId()).thenReturn(orgId);
    }

    @Test
    void authorized_school_owner_can_self_assign_parent() {
        Organization org = Organization.builder().id(orgId).slug("myschool").name("My School").build();
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        when(authorizationService.isSchoolOwnerInOrganization(userId, orgId)).thenReturn(true);
        Role ownerRole = mock(Role.class);
        when(ownerRole.getName()).thenReturn("SCHOOL_OWNER");
        UserRoleAssignment ownerAssign = mock(UserRoleAssignment.class);
        when(ownerAssign.getOrganization()).thenReturn(org);
        when(ownerAssign.getRole()).thenReturn(ownerRole);
        when(assignmentRepository.findByUserId(userId)).thenReturn(List.of(ownerAssign));
        Role parentRole = mock(Role.class);
        when(parentRole.getName()).thenReturn("PARENT");
        when(parentRole.isActive()).thenReturn(true);
        when(parentRole.isSystemRole()).thenReturn(true);
        when(roleRepository.findByOrganizationIdAndName(orgId, "PARENT")).thenReturn(Optional.of(parentRole));
        User user = mock(User.class);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        authService.selfAssignParentRole("myschool");
        verify(assignmentRepository).save(any(UserRoleAssignment.class));
    }

    @Test
    void non_owner_cannot_self_assign() {
        Organization org = Organization.builder().id(orgId).slug("myschool").name("My School").build();
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        Role teacherRole = mock(Role.class);
        when(teacherRole.getName()).thenReturn("TEACHER");
        UserRoleAssignment ta = mock(UserRoleAssignment.class);
        when(ta.getOrganization()).thenReturn(org);
        when(ta.getRole()).thenReturn(teacherRole);
        when(assignmentRepository.findByUserId(userId)).thenReturn(List.of(ta));
        assertThatThrownBy(() -> authService.selfAssignParentRole("myschool"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void cross_organization_slug_rejected() {
        Organization org = Organization.builder().id(orgId).slug("myschool").name("My School").build();
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        assertThatThrownBy(() -> authService.selfAssignParentRole("otherschool"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void duplicate_parent_assignment_rejected() {
        Organization org = Organization.builder().id(orgId).slug("myschool").name("My School").build();
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        when(authorizationService.isSchoolOwnerInOrganization(userId, orgId)).thenReturn(true);
        Role ownerRole = mock(Role.class);
        when(ownerRole.getName()).thenReturn("SCHOOL_OWNER");
        UserRoleAssignment ownerAssign = mock(UserRoleAssignment.class);
        when(ownerAssign.getOrganization()).thenReturn(org);
        when(ownerAssign.getRole()).thenReturn(ownerRole);
        Role parentRole2 = mock(Role.class);
        when(parentRole2.getName()).thenReturn("PARENT");
        UserRoleAssignment parentAssign = mock(UserRoleAssignment.class);
        when(parentAssign.getOrganization()).thenReturn(org);
        when(parentAssign.getRole()).thenReturn(parentRole2);
        when(assignmentRepository.findByUserId(userId)).thenReturn(List.of(ownerAssign, parentAssign));
        assertThatThrownBy(() -> authService.selfAssignParentRole("myschool"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void inactive_or_invalid_parent_role_rejected() {
        Organization org = Organization.builder().id(orgId).slug("myschool").name("My School").build();
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        when(authorizationService.isSchoolOwnerInOrganization(userId, orgId)).thenReturn(true);
        Role ownerRole = mock(Role.class);
        when(ownerRole.getName()).thenReturn("SCHOOL_OWNER");
        UserRoleAssignment ownerAssign = mock(UserRoleAssignment.class);
        when(ownerAssign.getOrganization()).thenReturn(org);
        when(ownerAssign.getRole()).thenReturn(ownerRole);
        when(assignmentRepository.findByUserId(userId)).thenReturn(List.of(ownerAssign));
        Role parentRole = mock(Role.class);
        when(parentRole.isActive()).thenReturn(false);
        when(parentRole.isSystemRole()).thenReturn(true);
        when(roleRepository.findByOrganizationIdAndName(orgId, "PARENT")).thenReturn(Optional.of(parentRole));
        assertThatThrownBy(() -> authService.selfAssignParentRole("myschool"))
                .isInstanceOf(ResponseStatusException.class);
    }
}