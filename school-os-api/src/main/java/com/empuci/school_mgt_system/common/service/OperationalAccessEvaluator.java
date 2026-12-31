package com.empuci.school_mgt_system.common.service;

import com.empuci.school_mgt_system.common.modulesettings.ManagedModule;
import com.empuci.school_mgt_system.common.modulesettings.ModuleActivationService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/**
 * Centralized fail-closed gate for Hostel & Transportation operational actions (ADR-03 / ADR-04).
 *
 * <p>Checks in order: authenticated session, live active/unarchived user in DB (defeating
 * stale-JWT window after deactivation), tenant/branch match, effective module state (for writes),
 * permission code (without SCHOOL_OWNER bypass on restricted/assignment-bound codes), and
 * optional resource scope / domain assignment confirmation.</p>
 */
@Service
@RequiredArgsConstructor
public class OperationalAccessEvaluator {

    private final SecurityContextHelper securityContextHelper;
    private final UserRepository userRepository;
    private final AuthorizationService authorizationService;
    private final ModuleActivationService moduleActivationService;

    public AuthenticatedUser requireActiveUser(UUID organizationId) {
        AuthenticatedUser user = securityContextHelper.getAuthenticatedUser();
        if (user == null || user.userId() == null || user.organizationId() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required");
        }
        if (organizationId == null || !user.organizationId().equals(organizationId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cross-tenant access denied");
        }
        UUID tenantId = TenantContext.getOrganizationId();
        if (tenantId != null && !tenantId.equals(organizationId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tenant mismatch");
        }
        boolean active = userRepository.findByIdAndOrganizationId(user.userId(), organizationId)
                .map(u -> Boolean.TRUE.equals(u.getIsActive()) && !Boolean.TRUE.equals(u.getIsArchived()))
                .orElse(false);
        if (!active) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "User account is deactivated or archived");
        }
        return user;
    }

    public AuthenticatedUser requireOperationalWrite(
            UUID organizationId,
            UUID branchId,
            ManagedModule module,
            String permissionCode,
            ResourceType resourceType,
            UUID resourceId,
            boolean activeDomainAssignmentVerified
    ) {
        AuthenticatedUser user = requireActiveUser(organizationId);
        moduleActivationService.assertEnabledForWrite(organizationId, branchId, module);

        if (AuthorizationService.isAssignmentBoundPermission(permissionCode) && !activeDomainAssignmentVerified) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "An active assignment is required for " + permissionCode
            );
        }
        boolean allowed = resourceType != null && resourceId != null
                ? authorizationService.hasResourceAccess(
                        user.userId(), organizationId, branchId, permissionCode, resourceType, resourceId)
                : authorizationService.hasPermission(user.userId(), organizationId, branchId, permissionCode);
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Missing permission: " + permissionCode);
        }
        return user;
    }

    public AuthenticatedUser requireHistoricalRead(
            UUID organizationId,
            UUID branchId,
            String permissionCode
    ) {
        AuthenticatedUser user = requireActiveUser(organizationId);
        moduleActivationService.assertAvailableForHistoricalRead(organizationId, branchId);
        if (!authorizationService.hasPermission(user.userId(), organizationId, branchId, permissionCode)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Missing permission: " + permissionCode);
        }
        return user;
    }
}
