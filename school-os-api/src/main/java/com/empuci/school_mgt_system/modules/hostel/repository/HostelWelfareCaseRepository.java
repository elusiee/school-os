package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelWelfareCase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelWelfareCaseRepository extends JpaRepository<HostelWelfareCase, UUID> {
    List<HostelWelfareCase> findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(UUID organizationId, UUID branchId);
    Optional<HostelWelfareCase> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
}
