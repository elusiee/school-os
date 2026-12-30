package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyBulkOperation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.UUID;

public interface GatePolicyBulkOperationRepository
        extends JpaRepository<GatePolicyBulkOperation, UUID> {
    Optional<GatePolicyBulkOperation> findByOrganization_IdAndOperationId(
            UUID organizationId,
            UUID operationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<GatePolicyBulkOperation> findForUpdateByOrganization_IdAndOperationId(
            UUID organizationId,
            UUID operationId);
}
