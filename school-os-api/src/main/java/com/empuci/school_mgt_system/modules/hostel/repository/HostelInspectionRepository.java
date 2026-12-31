package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelInspection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface HostelInspectionRepository extends JpaRepository<HostelInspection, UUID> {
    List<HostelInspection> findByOrganizationIdAndBranchIdOrderByInspectedAtDesc(UUID organizationId, UUID branchId);
}
