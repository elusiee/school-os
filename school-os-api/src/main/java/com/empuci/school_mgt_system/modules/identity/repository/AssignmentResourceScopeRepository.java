package com.empuci.school_mgt_system.modules.identity.repository;

import com.empuci.school_mgt_system.modules.identity.entity.AssignmentResourceScope;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface AssignmentResourceScopeRepository
        extends JpaRepository<AssignmentResourceScope, UUID> {

    List<AssignmentResourceScope> findByAssignment_IdIn(
            List<UUID> assignmentIds
    );

    List<AssignmentResourceScope> findByAssignment_IdInAndResourceType(
            List<UUID> assignmentIds,
            ResourceType resourceType
    );

    @Query("""
        SELECT DISTINCT s.resourceId
        FROM AssignmentResourceScope s
        JOIN s.assignment a
        JOIN a.role r
        JOIN r.rolePermissions rp
        JOIN rp.permission p
        WHERE a.user.id = :userId
          AND a.organization.id = :organizationId
          AND r.active = true
          AND p.code = :permissionCode
          AND s.resourceType = :resourceType
          AND (
              a.scopeType =
                  com.empuci.school_mgt_system.modules.identity.entity.ScopeType.ORGANIZATION

              OR

              (
                  a.scopeType =
                      com.empuci.school_mgt_system.modules.identity.entity.ScopeType.BRANCH
                  AND a.branch.id = :branchId
              )
          )
    """)
    List<UUID> findAccessibleResourceIds(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("permissionCode") String permissionCode,
            @Param("resourceType") ResourceType resourceType
    );

    List<AssignmentResourceScope> findByAssignmentId(UUID id);
}
