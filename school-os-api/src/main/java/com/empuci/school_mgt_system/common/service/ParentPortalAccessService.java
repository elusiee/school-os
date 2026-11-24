package com.empuci.school_mgt_system.common.service;

import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * Shared parent-child relationship checks.
 *
 * <p>Parent portal access is school-wide: a parent can be linked to children in different
 * branches. Every child-facing read must verify the link in addition to the normal
 * permission code so one parent can never read another parent's child.</p>
 */
@Service
@RequiredArgsConstructor
public class ParentPortalAccessService {

    public static final String PORTAL_PERMISSION = "PARENT_PORTAL_VIEW";

    private final ParentStudentMappingRepository parentStudentMappingRepository;
    private final AuthorizationService authorizationService;

    public boolean isParentPortalUser(UUID userId, UUID organizationId) {
        if (userId == null || organizationId == null) {
            return false;
        }
        return authorizationService.hasOrganizationPermission(
                userId,
                organizationId,
                null,
                PORTAL_PERMISSION
        );
    }

    public boolean isParentPortalUser(UUID userId) {
        return isParentPortalUser(userId, TenantContext.getOrganizationId());
    }

    public List<UUID> linkedChildIds(UUID parentUserId, UUID organizationId) {
        if (parentUserId == null || organizationId == null) {
            return List.of();
        }
        return parentStudentMappingRepository
                .findByParentAndOrganization(parentUserId, organizationId)
                .stream()
                .map(mapping -> mapping.getStudentProfile().getId())
                .toList();
    }

    public boolean isLinkedChild(UUID parentUserId, UUID studentId, UUID organizationId) {
        if (parentUserId == null || studentId == null || organizationId == null) {
            return false;
        }
        return parentStudentMappingRepository
                .findByParentStudentAndOrganization(parentUserId, studentId, organizationId)
                .isPresent();
    }

    /**
     * Call from child-facing services before returning any student data. A parent sees only
     * linked children; staff continue through their normal RBAC/resource checks.
     */
    public void requireChildAccess(UUID userId, UUID organizationId, UUID studentId) {
        if (isParentPortalUser(userId, organizationId)
                && !isLinkedChild(userId, studentId, organizationId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You are not linked to this student"
            );
        }
    }
}
