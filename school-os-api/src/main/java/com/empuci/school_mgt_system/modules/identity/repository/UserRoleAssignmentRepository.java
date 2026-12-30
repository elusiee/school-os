package com.empuci.school_mgt_system.modules.identity.repository;

import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.UserRoleAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRoleAssignmentRepository extends JpaRepository<UserRoleAssignment, UUID> {
    List<UserRoleAssignment> findByUserId(UUID userId);

    @Query("""
        select count(a) > 0 from UserRoleAssignment a
        where a.user.id = :userId
          and upper(a.role.name) in ('PARENT', 'STUDENT')
        """)
    boolean existsPortalRole(@Param("userId") UUID userId);

    @Query("""
        SELECT COUNT(a) > 0
        FROM UserRoleAssignment a
        WHERE a.user.id = :userId
          AND a.organization.id = :organizationId
          AND a.role.organization.id = :organizationId
          AND upper(a.role.name) = 'PARENT'
          AND a.role.active = true
          AND (
              a.scopeType = com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION
              OR a.branch.id = :branchId
          )
        """)
    boolean hasActiveParentRoleInBranch(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId);
    Optional<UserRoleAssignment> findByIdAndUserIdAndBranchId(UUID id, UUID userId, UUID branchId);
    Optional<UserRoleAssignment> findByUserIdAndBranchIdAndRole(UUID userId, UUID branchId, Role role);

    // find all roles for a user in a specific branch
    @Query("SELECT ubr FROM UserRoleAssignment ubr WHERE ubr.user.id = :userId AND ubr.branch.id = :branchId")
    List<UserRoleAssignment> findByUserIdAndBranchId(UUID userId, UUID branchId);

    // find by userId and role, but return a list of UserRoleAssignment instead of Optional
    Optional<UserRoleAssignment> findByUserIdAndRole(UUID userId, Role role);

    @Query("""
    SELECT DISTINCT a
    FROM UserRoleAssignment a
    JOIN FETCH a.role r
    LEFT JOIN FETCH r.rolePermissions rp
    LEFT JOIN FETCH rp.permission p
    WHERE a.user.id = :userId
      AND r.active = true
""")
    List<UserRoleAssignment> findAssignmentsWithRolesAndPermissions(
            @Param("userId") UUID userId
    );

    @Query("""
    SELECT DISTINCT a
    FROM UserRoleAssignment a
    JOIN FETCH a.role r
    LEFT JOIN FETCH r.rolePermissions rp
    LEFT JOIN FETCH rp.permission p
    WHERE a.user.id = :userId
      AND a.organization.id = :organizationId
      AND r.active = true
      AND (
          a.scopeType = com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION
          OR (
              a.scopeType = com.empuci.school_mgt_system.modules.identity.entity.ScopeType.BRANCH
              AND a.branch.id = :branchId
          )
      )
""")
    List<UserRoleAssignment> findEffectiveAssignments(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId
    );

    // Pulls absolutely everything across branches during login initialization
    @Query("SELECT distinct a FROM UserRoleAssignment a " +
            "LEFT JOIN FETCH a.role r " +
            "LEFT JOIN FETCH r.rolePermissions rp " +
            "LEFT JOIN FETCH rp.permission p " +
            "WHERE a.user.id = :userId AND r.active = true")
    List<UserRoleAssignment> findAllByUserIdWithRolesAndPermissions(@Param("userId") UUID userId);

    // Pulls roles targeting either the organization scope (branch_id IS NULL) OR the current campus branch_id
    @Query("SELECT distinct a FROM UserRoleAssignment a " +
            "LEFT JOIN FETCH a.role r " +
            "LEFT JOIN FETCH r.rolePermissions rp " +
            "LEFT JOIN FETCH rp.permission p " +
            "WHERE a.user.id = :userId " +
            "AND r.active = true " +
            "AND (a.scopeType = 'ORGANIZATION' OR a.branch.id = :branchId)")
    List<UserRoleAssignment> findEffectiveAssignmentsByUserIdAndBranchId(@Param("userId") UUID userId, @Param("branchId") UUID branchId);

    @Query("""
    SELECT DISTINCT a
    FROM UserRoleAssignment a
    JOIN FETCH a.role r
    LEFT JOIN FETCH r.rolePermissions rp
    LEFT JOIN FETCH rp.permission p
    WHERE a.user.id = :userId
      AND a.organization.id = :organizationId
      AND r.active = true
      AND (
          a.scopeType =
              com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION

          OR (
              a.scopeType =
                  com.empuci.school_mgt_system.modules.identity.entity.ScopeType.BRANCH
              AND a.branch.id = :branchId
          )
      )
""")
    List<UserRoleAssignment> findEffectiveAssignmentsByUserIdAndBranchId(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId
    );

    @Query("""
    SELECT DISTINCT a
    FROM UserRoleAssignment a
    JOIN FETCH a.role r
    LEFT JOIN FETCH r.rolePermissions rp
    LEFT JOIN FETCH rp.permission p
    LEFT JOIN FETCH a.organization o
    LEFT JOIN FETCH a.branch b
    WHERE a.user.id = :userId
      AND a.organization.id = :organizationId
      AND r.active = true
""")
    List<UserRoleAssignment> findAllAuthorizationAssignments(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId
    );

    @Query("""
    SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END
    FROM UserRoleAssignment a
    JOIN a.role r
    WHERE a.user.id = :userId
      AND a.organization.id = :organizationId
      AND a.scopeType =
          com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION
      AND r.active = true
""")
    boolean existsOrganizationScope(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId
    );

    @Query("""
        SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END
        FROM UserRoleAssignment a
        JOIN a.user u
        JOIN a.role r
        WHERE a.user.id = :userId
          AND a.organization.id = :organizationId
          AND u.organization.id = :organizationId
          AND r.organization.id = :organizationId
          AND a.scopeType =
              com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION
          AND r.active = true
          AND r.systemRole = true
          AND upper(r.name) = 'SCHOOL_OWNER'
          AND u.isActive = true
          AND u.isArchived = false
        """)
    boolean existsActiveSchoolOwner(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId
    );

    boolean existsByUserId(UUID userId);

    boolean existsByUserIdAndRoleIdAndBranchIsNull(
            UUID userId,
            UUID roleId
    );

    boolean existsByUser_IdAndRole_IdAndBranch_Id(
            UUID userId,
            UUID roleId,
            UUID branchId
    );

    @Query("""
        select case when count(a) > 0 then true else false end
        from UserRoleAssignment a
        where a.organization.id = :organizationId
          and a.role.id = :roleId
          and a.role.active = true
          and (a.branch.id = :branchId or a.scopeType =
              com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION)
    """)
    boolean existsRoleInBranch(@Param("organizationId") UUID organizationId,
                               @Param("roleId") UUID roleId,
                               @Param("branchId") UUID branchId);

    @Query("""
        SELECT COUNT(a) > 0
        FROM UserRoleAssignment a
        JOIN a.role r
        JOIN r.rolePermissions rp
        JOIN rp.permission p
        WHERE a.user.id = :userId
          AND a.organization.id = :organizationId
          AND r.active = true
          AND p.code = :permissionCode
          AND (
              a.scopeType = com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION
              OR (
                  a.scopeType = com.empuci.school_mgt_system.modules.identity.entity.ScopeType.BRANCH
                  AND a.branch.id = :branchId
              )
          )
          AND NOT EXISTS (
              SELECT 1 FROM AssignmentResourceScope s WHERE s.assignment.id = a.id
          )
    """)
    boolean hasUnrestrictedAccess(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("permissionCode") String permissionCode
    );

    /**
     * Unrestricted access for classroom/resource-scoped permissions is granted only by an
     * ORGANIZATION-scoped assignment with no resource-scope rows. BRANCH-scoped assignments
     * without scope rows must not implicitly grant branch-wide classroom access.
     */
    @Query("""
        SELECT COUNT(a) > 0
        FROM UserRoleAssignment a
        JOIN a.role r
        JOIN r.rolePermissions rp
        JOIN rp.permission p
        WHERE a.user.id = :userId
          AND a.organization.id = :organizationId
          AND r.active = true
          AND p.code = :permissionCode
          AND a.scopeType = com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION
          AND NOT EXISTS (
              SELECT 1 FROM AssignmentResourceScope s WHERE s.assignment.id = a.id
          )
    """)
    boolean hasUnrestrictedOrganizationAccess(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId,
            @Param("permissionCode") String permissionCode
    );


    @Query("""
    SELECT COUNT(a) > 0
    FROM UserRoleAssignment a
    JOIN a.role r
    JOIN r.rolePermissions rp
    JOIN rp.permission p
    WHERE a.user.id = :userId
      AND a.organization.id = :organizationId
      AND r.active = true
      AND p.code = :permissionCode
      AND (
          a.scopeType = com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION
          OR (
              a.scopeType = com.empuci.school_mgt_system.modules.identity.entity.ScopeType.BRANCH
              AND a.branch.id = :branchId
          )
      )
      AND EXISTS (
          SELECT 1 FROM AssignmentResourceScope s
          WHERE s.assignment.id = a.id
            AND s.resourceType = com.empuci.school_mgt_system.modules.identity.entity.ResourceType.CLASS_SECTION
      )
      AND NOT EXISTS (
          SELECT 1 FROM AssignmentResourceScope s2
          WHERE s2.assignment.id = a.id
            AND s2.resourceType = :resourceType
      )
""")
    boolean hasSectionScopedAccessWithoutTypeScope(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("permissionCode") String permissionCode,
            @Param("resourceType") com.empuci.school_mgt_system.modules.identity.entity.ResourceType resourceType
    );

    List<UserRoleAssignment> findByUserIdAndOrganizationId(UUID currentUserId, UUID organizationId);
}