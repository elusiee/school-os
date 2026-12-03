package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.GateLocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface GateLocationRepository extends JpaRepository<GateLocation, UUID> {
    java.util.Optional<GateLocation> findByIdAndBranchIdAndOrganizationId(
            UUID id, UUID branchId, UUID organizationId);
}
