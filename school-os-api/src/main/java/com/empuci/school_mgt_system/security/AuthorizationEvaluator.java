package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.UUID;

@Slf4j
@Component("authorizationEvaluator")
@RequiredArgsConstructor
public class AuthorizationEvaluator {

    private final ParentStudentMappingRepository parentStudentMappingRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityContextHelper;
    private final BranchRepository branchRepository;

    public boolean canAccessStudentData(UUID studentId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }

        // PARENT_VIEW is a staff capability. PARENT_PORTAL_VIEW is the dedicated
        // relationship-scoped entitlement; the legacy code is accepted for rolling
        // upgrades. In both cases the parent-child link below is the real gate.
        boolean isParent = auth.getAuthorities().stream()
                .anyMatch(a -> Objects.equals(a.getAuthority(), "PARENT_PORTAL_VIEW")
                        || Objects.equals(a.getAuthority(), "PARENT_VIEW"));
        if (!isParent) {
            return false;
        }

        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        UUID parentUserId = user != null ? user.userId() : null;
        UUID organizationId = user != null ? user.organizationId() : TenantContext.getOrganizationId();

        if (parentUserId == null && auth.getPrincipal() instanceof UUID principalUserId) {
            parentUserId = principalUserId;
        }
        if (parentUserId == null || organizationId == null || studentId == null) {
            return false;
        }

        return parentStudentMappingRepository
                .findByParentStudentAndOrganization(parentUserId, studentId, organizationId)
                .isPresent();
    }

    /**
     * Parent portal access is deliberately branch-agnostic: a parent's children can be in
     * different campuses. Organization scope is therefore required, and no BranchContext
     * value is consulted here.
     */
    public boolean hasParentPortalPermission(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        if (user == null) {
            return false;
        }

        return authorizationService.hasOrganizationPermission(
                user.userId(),
                user.organizationId(),
                null,
                "PARENT_PORTAL_VIEW"
        );
    }
    public boolean hasPermission(
            String permission,
            UUID branchId
    ) {

        AuthenticatedUser user =
                securityContextHelper.getAuthenticatedUser();

        return authorizationService.hasPermission(
                user.userId(),
                user.organizationId(),
                branchId,
                permission
        );
    }

    public boolean hasPermission(
            Authentication authentication,
            String permission
    ) {
        return hasPermission(authentication, permission, BranchContext.getBranchId());
    }

    public boolean hasPermission(
            Authentication authentication,
            String permission,
            UUID requestedBranchId
    ) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        if (user == null) {
            return false;
        }

        UUID branchId = requestedBranchId == null ? BranchContext.getBranchId() : requestedBranchId;
        if (branchId != null && branchRepository.findByIdAndOrganizationId(
                branchId, user.organizationId()).isEmpty()) {
            return false;
        }

        return authorizationService.hasPermission(
                user.userId(),
                user.organizationId(),
                branchId,
                permission
        );
    }


    /** Gateway settings expose SMTP/SMS/WhatsApp secrets: only the school owner may read or change them. */
    public boolean hasSchoolOwnerRole(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        if (user == null) {
            return false;
        }
        return authorizationService.getUserRoles(user.userId(), user.organizationId())
                .stream()
                .anyMatch(role -> "SCHOOL_OWNER".equalsIgnoreCase(role));
    }

    public boolean hasOrganizationPermission(
            Authentication authentication,
            String permission
    ) {
        if (authentication == null ||
                !authentication.isAuthenticated()) {
            return false;
        }

        AuthenticatedUser user =
                securityContextHelper.getAuthenticatedUser();

        if (user == null || user.userId() == null || user.organizationId() == null) {
            return false;
        }

        return authorizationService.hasOrganizationPermission(
                user.userId(),
                user.organizationId(),
                null,
                permission
        );
    }


    public boolean hasResourcePermission(
            Authentication authentication,
            String permission,
            ResourceType resourceType,
            UUID resourceId
    ) {
        if (!hasPermission(authentication, permission) || resourceId == null) {
            return false;
        }

        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        return authorizationService.hasResourceAccess(
                user.userId(),
                user.organizationId(),
                BranchContext.getBranchId(),
                permission,
                resourceType,
                resourceId
        );
    }

}