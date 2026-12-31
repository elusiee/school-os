package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelWelfareCaseHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface HostelWelfareCaseHistoryRepository extends JpaRepository<HostelWelfareCaseHistory, UUID> {
    List<HostelWelfareCaseHistory> findByOrganizationIdAndBranchIdAndCaseIdOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId, UUID caseId);
}
