package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelWelfareAccessLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface HostelWelfareAccessLogRepository extends JpaRepository<HostelWelfareAccessLog, UUID> {
    List<HostelWelfareAccessLog> findByOrganizationIdAndBranchIdAndCaseIdOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId, UUID caseId);
}
