package com.empuci.school_mgt_system.modules.audit.repository;

import com.empuci.school_mgt_system.modules.audit.entity.AuditLog;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID>, JpaSpecificationExecutor<AuditLog> {
    @Query("""
        select a from AuditLog a
        where a.organization.id = :organizationId
          and (:branchId is null or a.branch.id = :branchId or a.branch is null)
          and (:action is null or a.action = :action)
          and (:entityType is null or a.entityType = :entityType)
          and (:from is null or a.createdAt >= :from)
          and (:to is null or a.createdAt <= :to)
        order by a.createdAt desc
        """)
    Page<AuditLog> search(@Param("organizationId") UUID organizationId,
                          @Param("branchId") UUID branchId,
                          @Param("action") String action,
                          @Param("entityType") String entityType,
                          @Param("from") Instant from,
                          @Param("to") Instant to,
                          Pageable pageable);

    List<AuditLog> findByOrganizationIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(UUID organizationId, String entityType, UUID entityId);
}
