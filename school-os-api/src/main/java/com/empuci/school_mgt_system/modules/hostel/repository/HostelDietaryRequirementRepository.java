package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelDietaryRequirement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelDietaryRequirementRepository extends JpaRepository<HostelDietaryRequirement, UUID> {
    List<HostelDietaryRequirement> findByOrganizationIdAndBranchIdAndStudentProfileIdOrderBySeverityDescCreatedAtDesc(
            UUID organizationId, UUID branchId, UUID studentProfileId);
    Optional<HostelDietaryRequirement> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
}
