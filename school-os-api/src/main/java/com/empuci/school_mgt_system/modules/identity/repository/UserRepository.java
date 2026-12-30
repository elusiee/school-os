package com.empuci.school_mgt_system.modules.identity.repository;

import com.empuci.school_mgt_system.modules.identity.entity.Role;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);
    Optional<User> findByIdAndOrganizationId(UUID id, UUID organizationId);

    boolean existsByOrganizationIdAndEmail(UUID organizationId, String email);

    Page<User> findByOrganizationId(UUID organizationId, Pageable pageable);

    @Query("""
        select distinct u from User u join UserRoleAssignment a on a.user.id = u.id
        where u.organization.id = :organizationId and upper(a.role.name) <> 'PARENT'
        """)
    Page<User> findStaffByOrganizationId(@Param("organizationId") UUID organizationId, Pageable pageable);

    @Query("""
        select distinct u from User u join UserRoleAssignment a on a.user.id = u.id
        where u.organization.id = :organizationId
          and upper(a.role.name) <> 'PARENT'
          and (a.branch.id = :branchId or a.scopeType = com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION)
        """)
    Page<User> findStaffByOrganizationIdAndBranchId(@Param("organizationId") UUID organizationId,
                                                    @Param("branchId") UUID branchId, Pageable pageable);

    Page<User> findByOrganizationIdAndFirstNameContainingIgnoreCaseOrOrganizationIdAndLastNameContainingIgnoreCase(
            UUID orgId1, String firstName,
            UUID orgId2, String lastName,
            Pageable pageable
    );

    // 1. ORGANIZATION-WIDE LOOKUPS BY ROLE
    @Query(value = "SELECT u.email FROM users u " +
            "INNER JOIN user_role_assignments r ON u.id = r.user_id " +
            "INNER JOIN roles ro ON r.role_id = ro.id " +
            "WHERE u.organization_id = :organizationId " +
            "AND ro.name = :roleName",
            nativeQuery = true)
    List<String> findEmailsByRole(@Param("organizationId") UUID organizationId, @Param("roleName") String roleName);

    @Query(value = "SELECT u.phone FROM users u " +
            "INNER JOIN user_role_assignments r ON u.id = r.user_id " +
            "INNER JOIN roles ro ON r.role_id = ro.id " +
            "WHERE u.organization_id = :organizationId " +
            "AND ro.name = :roleName",
            nativeQuery = true)
    List<String> findPhonesByRole(@Param("organizationId") UUID organizationId, @Param("roleName") String roleName);


    // 2. SPECIFIC BRANCH-LEVEL LOOKUPS BY ROLE
    @Query(value = "SELECT u.email FROM users u " +
            "INNER JOIN user_role_assignments r ON u.id = r.user_id " +
            "INNER JOIN roles ro ON r.role_id = ro.id " +
            "WHERE u.organization_id = :organizationId " +
            "AND (r.branch_id = :branchId OR r.scope_type = 'ORGANIZATION') AND ro.name = :roleName",
            nativeQuery = true)
    List<String> findEmailsByBranchAndRole(@Param("organizationId") UUID organizationId, @Param("branchId") UUID branchId, @Param("roleName") String roleName);

    @Query(value = "SELECT u.phone FROM users u " +
            "INNER JOIN user_role_assignments r ON u.id = r.user_id " +
            "INNER JOIN roles ro ON r.role_id = ro.id " +
            "WHERE u.organization_id = :organizationId " +
            "AND (r.branch_id = :branchId OR r.scope_type = 'ORGANIZATION') AND ro.name = :roleName",
            nativeQuery = true)
    List<String> findPhonesByBranchAndRole(@Param("organizationId") UUID organizationId, @Param("branchId") UUID branchId, @Param("roleName") String roleName);


    // 3. GLOBAL ORGANIZATION-WIDE LOOKUPS (REGARDLESS OF ROLES)
    @Query(value = "SELECT u.email FROM users u " +
            "WHERE u.organization_id = :organizationId",
            nativeQuery = true)
    List<String> findAllEmails(@Param("organizationId") UUID organizationId);

    @Query(value = "SELECT u.phone FROM users u " +
            "WHERE u.organization_id = :organizationId",
            nativeQuery = true)
    List<String> findAllPhones(@Param("organizationId") UUID organizationId);


    // 4. GLOBAL BRANCH-LEVEL LOOKUPS (REGARDLESS OF ROLES)
    @Query(value = "SELECT distinct u.email FROM users u " +
            "INNER JOIN user_role_assignments r ON u.id = r.user_id " +
            "WHERE u.organization_id = ?#{T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()} " +
            "AND r.branch_id = :branchId",
            nativeQuery = true)
    List<String> findAllEmailsByBranch(@Param("branchId") UUID branchId);

    @Query(value = "SELECT distinct u.phone FROM users u " +
            "INNER JOIN user_role_assignments r ON u.id = r.user_id " +
            "WHERE u.organization_id = ?#{T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()} " +
            "AND r.branch_id = :branchId",
            nativeQuery = true)
    List<String> findAllPhonesByBranch(@Param("branchId") UUID branchId);


    // 5. UTILITY AND LOOKUP METHODS
    @Query("SELECT u.email FROM User u WHERE u.id = :userId")
    Optional<String> findEmailByUserId(@Param("userId") UUID userId);

    @Query("SELECT u.phone FROM User u WHERE u.id = :userId")
    Optional<String> findPhoneByUserId(@Param("userId") UUID userId);

    @Query("SELECT u FROM User u WHERE u.email = :email")
    Optional<User> findByEmailIgnoreCase(@Param("email") String email);

    /**
     * Discovery-only lookup across all school organizations. Deliberately uses a
     * case-insensitive comparison against the discovery-normalised email; normal
     * login continues to use the exact, verbatim email lookup above.
     */
    @Query("SELECT u FROM User u WHERE lower(u.email) = :normalizedEmail")
    List<User> findAllByEmailIgnoreCase(@Param("normalizedEmail") String normalizedEmail);

    @Query("SELECT u FROM User u JOIN UserRoleAssignment a ON u.id = a.user.id " +
            "WHERE a.branch.id = :branchId AND a.role.name = :roleName")
    Page<User> findByBranchIdAndRole(@Param("branchId") UUID branchId, @Param("roleName") String roleName, Pageable pageable);

    @Query("SELECT u FROM User u JOIN UserRoleAssignment a ON u.id = a.user.id " +
            "WHERE a.branch.id = :branchId")
    Page<User> findByBranchId(@Param("branchId") UUID branchId, Pageable pageable);

    @Query("SELECT u FROM User u JOIN UserRoleAssignment a ON u.id = a.user.id " +
            "WHERE a.branch.id = :branchId AND a.role.name = :roleName")
    Page<User> findParentsOnly(@Param("branchId") UUID branchId, @Param("roleName") String roleName, Pageable pageable);

    @Query(
        value = """
            SELECT u
            FROM User u
            WHERE u.organization.id = :orgId
              AND (
                  EXISTS (
                      SELECT 1
                      FROM UserRoleAssignment a
                      WHERE a.user.id = u.id
                        AND a.organization.id = :orgId
                        AND a.role.organization.id = :orgId
                        AND upper(a.role.name) = 'PARENT'
                        AND a.role.active = true
                  )
                  OR EXISTS (
                      SELECT 1
                      FROM ParentStudentMapping m
                      WHERE m.parent.id = u.id
                        AND m.parent.organization.id = :orgId
                        AND m.studentProfile.organization.id = :orgId
                  )
              )
            """,
        countQuery = """
            SELECT COUNT(u)
            FROM User u
            WHERE u.organization.id = :orgId
              AND (
                  EXISTS (
                      SELECT 1
                      FROM UserRoleAssignment a
                      WHERE a.user.id = u.id
                        AND a.organization.id = :orgId
                        AND a.role.organization.id = :orgId
                        AND upper(a.role.name) = 'PARENT'
                        AND a.role.active = true
                  )
                  OR EXISTS (
                      SELECT 1
                      FROM ParentStudentMapping m
                      WHERE m.parent.id = u.id
                        AND m.parent.organization.id = :orgId
                        AND m.studentProfile.organization.id = :orgId
                  )
              )
            """
    )
    Page<User> findParentsByOrganization(@Param("orgId") UUID orgId, Pageable pageable);

    @Query("""
        SELECT DISTINCT u
        FROM User u
        WHERE u.organization.id = :orgId
          AND u.isActive = true
          AND u.isArchived = false
          AND EXISTS (
              SELECT 1
              FROM UserRoleAssignment a
              WHERE a.user.id = u.id
                AND a.organization.id = :orgId
                AND a.role.organization.id = :orgId
                AND upper(a.role.name) = 'PARENT'
                AND a.role.active = true
                AND (
                    a.scopeType = com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION
                    OR a.branch.id = :branchId
                )
          )
        ORDER BY u.lastName, u.firstName
        """)
    List<User> findActiveParentCandidatesByOrganizationAndBranch(
            @Param("orgId") UUID organizationId,
            @Param("branchId") UUID branchId);

    @Query("SELECT u FROM User u JOIN UserRoleAssignment a ON u.id = a.user.id " +
            "WHERE a.user.id = :userId AND a.branch.id = :activeBranchId")
    Optional<User> findByUserIdAndBranch(@Param("userId") UUID userId, @Param("activeBranchId") UUID activeBranchId);

    @Query("SELECT u.email FROM User u JOIN UserRoleAssignment a ON u.id = a.user.id " +
            "WHERE a.user.id = :userId AND a.branch.id = :activeBranchId")
    Optional<String> findEmailByUserIdInBranch(@Param("userId") UUID userId, @Param("activeBranchId") UUID activeBranchId);

    @Query("SELECT u.phone FROM User u JOIN UserRoleAssignment a ON u.id = a.user.id " +
            "WHERE a.user.id = :userId AND a.branch.id = :activeBranchId")
    Optional<String> findPhoneByUserIdInBranch(@Param("userId") UUID userId, @Param("activeBranchId") UUID activeBranchId);

    @Query("""
        SELECT r FROM User u
        JOIN UserRoleAssignment a ON u.id = a.user.id
        JOIN a.role r
        WHERE u.id = :userId
          AND a.organization.id = :organizationId
          AND r.active = true
    """)
    Set<Role> findActiveRolesByUserIdAndOrganizationId(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId
    );

    Optional<User> findByOrganizationIdAndEmail(UUID organizationId, String email);

    Optional<User> findByOrganizationIdAndId(UUID organizationId, UUID userId);


    boolean existsByIdAndOrganizationId(UUID userId, UUID organizationId);
    long countByOrganizationId(UUID organizationId);
    long countByOrganizationIdAndIsActiveTrue(UUID organizationId);

    long countByOrganizationIdAndIsArchivedTrue(UUID organizationId);

    /**
     * Counts billable staff accounts only. Parent-only and student-only login
     * accounts are excluded; a user holding any non-portal role counts as staff,
     * including a newly created account before its role is assigned.
     */
    @Query("""
        select count(distinct u) from User u
        where u.organization.id = :organizationId
          and u.isActive = true
          and (
            not exists (
              select 1 from UserRoleAssignment a
              where a.user.id = u.id
                and upper(a.role.name) in ('PARENT', 'STUDENT')
            )
            or exists (
              select 1 from UserRoleAssignment a
              where a.user.id = u.id
                and upper(a.role.name) not in ('PARENT', 'STUDENT')
            )
          )
        """)
    long countActiveStaffByOrganizationId(@Param("organizationId") UUID organizationId);

    @Query("""
        select count(distinct u) from User u join UserRoleAssignment a on a.user.id = u.id
        where u.organization.id = :organizationId
          and (a.branch.id = :branchId or a.scopeType = com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION)
    """)
    long countVisibleInBranch(@Param("organizationId") UUID organizationId, @Param("branchId") UUID branchId);

    Optional<User> findByIdAndOrganization_Id(UUID userId, UUID organizationId);

    @Query("""
        select count(a) > 0 from UserRoleAssignment a
        where a.user.id = :userId
          and a.organization.id = :organizationId
          and (a.scopeType = com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION
               or a.branch.id = :branchId)
          and upper(a.role.name) <> 'PARENT'
        """)
    boolean existsStaffAssignmentInBranch(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId);
}
