package com.empuci.school_mgt_system.modules.grading.repository;

import com.empuci.school_mgt_system.modules.grading.entity.ReportCardBranchSignatory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ReportCardBranchSignatoryRepository extends JpaRepository<ReportCardBranchSignatory, UUID> {
    Optional<ReportCardBranchSignatory> findByBranchIdAndOrganizationId(UUID branchId, UUID organizationId);
}
