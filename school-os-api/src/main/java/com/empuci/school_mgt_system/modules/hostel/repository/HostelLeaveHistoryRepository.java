package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelLeaveHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface HostelLeaveHistoryRepository extends JpaRepository<HostelLeaveHistory, UUID> {
    List<HostelLeaveHistory> findByOrganizationIdAndBranchIdAndLeaveRequestIdOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId, UUID leaveRequestId);
}
