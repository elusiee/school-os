package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.GateConfiguration;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface GateConfigurationRepository extends JpaRepository<GateConfiguration, UUID> {

    Optional<GateConfiguration> findByBranchIdAndOrganizationId(UUID branchId, UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select configuration
            from GateConfiguration configuration
            where configuration.branch.id = :branchId
              and configuration.organization.id = :organizationId
            """)
    Optional<GateConfiguration> findForUpdateByBranchIdAndOrganizationId(
            @Param("branchId") UUID branchId,
            @Param("organizationId") UUID organizationId);

    @Modifying
    @Query(value = """
            INSERT INTO gate_configurations
                (organization_id, branch_id, arrival_start_time, expected_arrival_time, dismissal_time)
            VALUES
                (:organizationId, :branchId, '06:00:00', '08:00:00', '15:00:00')
            ON CONFLICT (organization_id, branch_id) DO NOTHING
            """, nativeQuery = true)
    void insertDefaultIfMissing(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId);
}
