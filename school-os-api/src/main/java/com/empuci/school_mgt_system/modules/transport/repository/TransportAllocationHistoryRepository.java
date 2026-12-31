package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportAllocationHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TransportAllocationHistoryRepository extends JpaRepository<TransportAllocationHistory, UUID> {
    List<TransportAllocationHistory> findByOrganizationIdAndBranchIdAndAllocationIdOrderByRecordedAtDesc(
            UUID organizationId, UUID branchId, UUID allocationId);
}
