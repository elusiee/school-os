package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportRouteRevision;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportRouteRevisionRepository extends JpaRepository<TransportRouteRevision, UUID> {
    List<TransportRouteRevision> findByOrganizationIdAndBranchIdAndRouteIdOrderByRevisionNumberDesc(
            UUID organizationId, UUID branchId, UUID routeId);
    Optional<TransportRouteRevision> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    Optional<TransportRouteRevision> findFirstByOrganizationIdAndBranchIdAndRouteIdOrderByRevisionNumberDesc(
            UUID organizationId, UUID branchId, UUID routeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT rev FROM TransportRouteRevision rev WHERE rev.id = :id AND rev.organizationId = :orgId AND rev.branchId = :branchId")
    Optional<TransportRouteRevision> findForUpdate(@Param("id") UUID id, @Param("orgId") UUID orgId, @Param("branchId") UUID branchId);
}
