package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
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

    public boolean canAccessStudentData(UUID studentId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }

        // Parent ownership is separate from staff authorization. Staff permissions
        // are checked dynamically and the service must enforce the resource scope.
        boolean isParent = auth.getAuthorities().stream()
                .anyMatch(a -> Objects.equals(a.getAuthority(), "PARENT_VIEW"));
        if (!isParent) {
            return false;
        }

        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        if (user != null) {
            return parentStudentMappingRepository
                    .existsByParentUserIdAndStudentProfileId(user.userId(), studentId);
        }

        if (auth.getPrincipal() instanceof UUID parentUserId) {
            return parentStudentMappingRepository.existsByParentUserIdAndStudentProfileId(parentUserId, studentId);
        }
        return false;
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
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        if (user == null) {
            return false;
        }

        return authorizationService.hasPermission(
                user.userId(),
                user.organizationId(),
                BranchContext.getBranchId(),
                permission
        );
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

        if (user == null) {
            return false;
        }

        return authorizationService.hasOrganizationPermission(
                user.userId(),
                user.organizationId(),
                BranchContext.getBranchId(),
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