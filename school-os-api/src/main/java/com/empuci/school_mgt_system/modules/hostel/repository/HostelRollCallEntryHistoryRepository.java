package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelRollCallEntryHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface HostelRollCallEntryHistoryRepository extends JpaRepository<HostelRollCallEntryHistory, UUID> {
    List<HostelRollCallEntryHistory> findByOrganizationIdAndBranchIdAndEntryIdOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId, UUID entryId);
}
