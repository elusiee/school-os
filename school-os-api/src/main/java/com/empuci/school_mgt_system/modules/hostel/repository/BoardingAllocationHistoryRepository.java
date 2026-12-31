package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.BoardingAllocationHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BoardingAllocationHistoryRepository extends JpaRepository<BoardingAllocationHistory, UUID> {
    List<BoardingAllocationHistory> findByOrganizationIdAndBranchIdAndAllocationIdOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId, UUID allocationId);
}
