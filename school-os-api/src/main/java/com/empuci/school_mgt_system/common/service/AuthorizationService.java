package com.empuci.school_mgt_system.common.service;

import com.empuci.school_mgt_system.modules.identity.dto.response.*;
import com.empuci.school_mgt_system.modules.identity.entity.*;
import com.empuci.school_mgt_system.modules.identity.repository.AssignmentResourceScopeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthorizationService {

    private final UserRoleAssignmentRepository assignmentRepository;
    private final AssignmentResourceScopeRepository resourceScopeRepository;

//    public AuthorizationResponse getAuthorization(
//            UUID userId,
//            UUID organizationId
//    ) {
//
//        List<UserRoleAssignment> assignments =
//                assignmentRepository.findAllAuthorizationAssignments(
//                        userId,
//                        organizationId
//                );
//
//        List<AuthorizationAssignment> result =
//                assignments.stream()
//                        .map(this::toAuthorizationAssignment)
//                        .toList();
//
//        return new AuthorizationResponse(
//                userId,
//                organizationId,
//                result
//        );
//    }

    public AuthorizationResponse getAuthorization(
            UUID userId,
            UUID organizationId
    ) {
        List<UserRoleAssignment> assignments =
                assignmentRepository.findAllAuthorizationAssignments(
                        userId, organizationId);

        List<UUID> assignmentIds = assignments.stream()
                .map(UserRoleAssignment::getId)
                .toList();

        Map<UUID, List<AssignmentResourceScope>> scopesByAssignment =
                assignmentIds.isEmpty()
                        ? Map.of()
                        : resourceScopeRepository.findByAssignment_IdIn(assignmentIds)
                        .stream()
                        .collect(Collectors.groupingBy(
                                scope -> scope.getAssignment().getId()));

        List<AuthorizationAssignment> result = assignments.stream()
                .map(assignment -> toAuthorizationAssignment(
                        assignment,
                        scopesByAssignment.getOrDefault(assignment.getId(), List.of())))
                .toList();

        return new AuthorizationResponse(userId, organizationId, result);
    }

    public Set<String> getUserPermissions(
            UUID userId,
            UUID organizationId
    ) {
        return getAuthorization(userId, organizationId)
                .assignments()
                .stream()
                .flatMap(a -> a.permissions().stream())
                .collect(Collectors.toSet());
    }

    public Set<String> getUserPermissions(
            UUID userId,
            UUID organizationId,
            UUID branchId
    ) {
        return assignmentRepository.findEffectiveAssignments(userId, organizationId, branchId)
                .stream()
                .flatMap(assignment -> assignment.getRole().getRolePermissions().stream())
                .map(rolePermission -> rolePermission.getPermission().getCode())
                .collect(Collectors.toSet());
    }
    public Set<String> getUserRoles(
            UUID userId,
            UUID organizationId
    ) {
        return getAuthorization(userId, organizationId)
                .assignments()
                .stream()
                .map(a -> a.role().name())
                .collect(Collectors.toSet());
    }

    public Set<String> getUserRoles(
            UUID userId,
            UUID organizationId,
            UUID branchId
    ) {
        return assignmentRepository
                .findEffectiveAssignments(userId, organizationId, branchId)
                .stream()
                .map(a -> a.getRole().getName())
                .collect(Collectors.toSet());
    }

    private AuthorizationAssignment toAuthorizationAssignment(
            UserRoleAssignment assignment,
            List<AssignmentResourceScope> scopes
    ) {

        Role role = assignment.getRole();

        RoleInfo roleInfo = new RoleInfo(
                role.getId(),
                role.getName(),
                role.getDescription(),
                role.isSystemRole()
        );

        BranchInfo branchInfo = null;

        if (assignment.getBranch() != null) {
            branchInfo = new BranchInfo(
                    assignment.getBranch().getId(),
                    assignment.getBranch().getName()
            );
        }

        OrganizationInfo organizationInfo =
                new OrganizationInfo(
                        assignment.getOrganization().getId(),
                        assignment.getOrganization().getName()
                );

//        List<AssignmentResourceScope> scopes = resourceScopeRepository.findByAssignmentId(assignment.getId());

        List<ResourceInfo> resourceInfos = scopes.stream()
                .map(scope -> new ResourceInfo(scope.getId(), scope.getResourceType(), scope.getResourceId()))
                .toList();

        ScopeInfo scopeInfo = new ScopeInfo(
                assignment.getScopeType(),
                organizationInfo,
                branchInfo,
                null,
                null,
                null,
                resourceInfos
        );

        List<String> permissions =
                role.getRolePermissions()
                        .stream()
                        .map(rp -> rp.getPermission().getCode())
                        .sorted()
                        .toList();

        return new AuthorizationAssignment(
                assignment.getId(),
                roleInfo,
                scopeInfo,
                permissions
        );
    }

    public boolean hasPermission(
            UUID userId,
            UUID organizationId,
            UUID branchId,
            String permissionCode
    ) {

        List<UserRoleAssignment> assignments =
                assignmentRepository.findEffectiveAssignments(
                        userId,
                        organizationId,
                        branchId
                );

        return assignments.stream()
                .flatMap(a -> a.getRole()
                        .getRolePermissions()
                        .stream())
                .map(rp -> rp.getPermission().getCode())
                .anyMatch(permissionCode::equals);
    }


    public boolean hasOrganizationPermission(
            UUID userId,
            UUID organizationId,
            UUID branchId,
            String permissionCode
    ) {
        return assignmentRepository
                .findEffectiveAssignments(userId, organizationId, branchId)
                .stream()
                .filter(a -> a.getScopeType() != null
                        && "ORGANIZATION".equals(
                        a.getScopeType().name()
                ))
                .anyMatch(a -> a.getRole()
                        .getRolePermissions()
                        .stream()
                        .anyMatch(rp -> permissionCode.equals(
                                rp.getPermission().getCode()
                        )));
    }


    public boolean hasOrganizationScope(
            UUID userId,
            UUID organizationId
    ) {

        return assignmentRepository
                .existsOrganizationScope(
                        userId,
                        organizationId
                );
    }

    public boolean hasBranchAccess(
            UUID userId,
            UUID organizationId,
            UUID branchId
    ) {

        return !assignmentRepository
                .findEffectiveAssignments(
                        userId,
                        organizationId,
                        branchId
                )
                .isEmpty();
    }

//    public ResourceAccess getAccessibleResourceIds(
//            UUID userId,
//            UUID organizationId,
//            UUID branchId,
//            String permissionCode,
//            ResourceType resourceType
//    ) {
//        if (userId == null || organizationId == null || permissionCode == null || resourceType == null) {
//            return new ResourceAccess(false, Collections.emptySet());
//        }
//
//        List<UserRoleAssignment> assignments = assignmentRepository.findEffectiveAssignments(
//                userId,
//                organizationId,
//                branchId
//        );
//
//        List<UserRoleAssignment> permissionAssignments = assignments.stream()
//                .filter(assignment -> assignment.getRole().getRolePermissions().stream()
//                        .anyMatch(rolePermission ->
//                                permissionCode.equals(rolePermission.getPermission().getCode())))
//                .toList();
//
//        if (permissionAssignments.isEmpty()) {
//            return new ResourceAccess(false, Collections.emptySet());
//        }
//
//        List<UUID> assignmentIds = permissionAssignments.stream()
//                .map(UserRoleAssignment::getId)
//                .toList();
//
//        List<AssignmentResourceScope> scopes =
//                resourceScopeRepository.findByAssignment_IdIn(assignmentIds);
//
//        Set<UUID> accessibleResourceIds = new HashSet<>();
//        boolean hasRestrictedAssignment = false;
//
//        for (UserRoleAssignment assignment : permissionAssignments) {
//            List<AssignmentResourceScope> assignmentScopes = scopes.stream()
//                    .filter(scope -> assignment.getId().equals(scope.getAssignment().getId()))
//                    .toList();
//
//            if (assignmentScopes.isEmpty()) {
//                return new ResourceAccess(true, Collections.emptySet());
//            }
//
//            boolean hasRequestedResourceType = assignmentScopes.stream()
//                    .anyMatch(scope -> scope.getResourceType() == resourceType);
//
//            if (!hasRequestedResourceType) {
//                continue;
//            }
//
//            hasRestrictedAssignment = true;
//            assignmentScopes.stream()
//                    .filter(scope -> scope.getResourceType() == resourceType)
//                    .map(AssignmentResourceScope::getResourceId)
//                    .forEach(accessibleResourceIds::add);
//        }
//
//        if (!hasRestrictedAssignment) {
//            return new ResourceAccess(false, Collections.emptySet());
//        }
//
//        return new ResourceAccess(false, accessibleResourceIds);
//    }

    public ResourceAccess getAccessibleResourceIds(
            UUID userId,
            UUID organizationId,
            UUID branchId,
            String permissionCode,
            ResourceType resourceType
    ) {
        // 1. Input Validation
        if (userId == null || organizationId == null || permissionCode == null || resourceType == null) {
            return new ResourceAccess(false, Collections.emptySet());
        }

        // 2. Check for Unrestricted Access
        // If the user has the permission but NO resource scopes attached to that assignment,
        // they are unrestricted within their branch/organization scope.
        boolean isUnrestricted = assignmentRepository.hasUnrestrictedAccess(
                userId, organizationId, branchId, permissionCode);

        if (isUnrestricted) {
            return new ResourceAccess(true, Collections.emptySet());
        }

        // 3. Fetch Restricted Resource IDs
        // If they are not unrestricted, they either have specific resource scopes,
        // or they have zero access.
        List<UUID> resourceIds = resourceScopeRepository.findAccessibleResourceIds(
                userId, organizationId, branchId, permissionCode, resourceType);

        // 4. Return the Result
        // If resourceIds is empty here, it perfectly means "Zero Access" because
        // we already verified they don't have Unrestricted Access in Step 2.
        return new ResourceAccess(false, new HashSet<>(resourceIds));
    }

    public boolean hasResourceAccess(
            UUID userId,
            UUID organizationId,
            UUID branchId,
            String permissionCode,
            ResourceType resourceType,
            UUID resourceId
    ) {
        if (resourceId == null) {
            return false;
        }

        ResourceAccess access = getAccessibleResourceIds(
                userId,
                organizationId,
                branchId,
                permissionCode,
                resourceType
        );

        return access.unrestricted() || access.resourceIds().contains(resourceId);
    }

    /**
     * Reference data (subjects, classes, assessment setup) is not student data. A user whose assignment is
     * scoped by class section may use it branch-wide. Explicit scopes of the requested type are still honoured.
     */
    public boolean hasCatalogAccess(UUID userId, UUID organizationId, UUID branchId,
                                    String permissionCode, ResourceType resourceType, UUID resourceId) {
        if (hasResourceAccess(userId, organizationId, branchId, permissionCode, resourceType, resourceId)) {
            return true;
        }
        if (userId == null || organizationId == null || resourceId == null) {
            return false;
        }
        return assignmentRepository.hasSectionScopedAccessWithoutTypeScope(
                userId, organizationId, branchId, permissionCode, resourceType);
    }

//    public ScopeType getUserScopeType(
//            UUID userId,
//            UUID organizationId,
//            UUID branchId
//    ){
//        return assignmentRepository.findEffectiveAssignments(userId, organizationId, branchId)
//                .stream()
//                .map(UserRoleAssignment::getScopeType)
//                .toList();
//    }
}
