package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportRoute;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportRouteRepository extends JpaRepository<TransportRoute, UUID> {
    List<TransportRoute> findByOrganizationIdAndBranchIdOrderByNameAsc(UUID organizationId, UUID branchId);
    Optional<TransportRoute> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    boolean existsByOrganizationIdAndBranchIdAndCodeIgnoreCase(UUID organizationId, UUID branchId, String code);

    /** Pessimistic row lock (SELECT ... FOR UPDATE) used for concurrent seat-capacity enforcement. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM TransportRoute r WHERE r.id = :id AND r.organizationId = :orgId AND r.branchId = :branchId")
    Optional<TransportRoute> findForUpdate(@Param("id") UUID id, @Param("orgId") UUID orgId, @Param("branchId") UUID branchId);
}
