package com.empuci.school_mgt_system.modules.academic.scheduling.repository;

import com.empuci.school_mgt_system.modules.academic.scheduling.entity.Venue;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VenueRepository extends JpaRepository<Venue, UUID> {
    List<Venue> findByBranchIdOrderByNameAsc(UUID branchId);
    List<Venue> findByBranchIdAndIsActiveTrueOrderByNameAsc(UUID branchId);
    Optional<Venue> findByIdAndBranchId(UUID id, UUID branchId);
    Optional<Venue> findByIdAndOrganizationId(UUID id, UUID organizationId);
    boolean existsByBranchIdAndName(UUID branchId, String name);
    boolean existsByBranchIdAndNameAndIdNot(UUID branchId, String name, UUID id);
}
