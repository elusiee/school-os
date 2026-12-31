package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportProviderBranch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportProviderBranchRepository extends JpaRepository<TransportProviderBranch, UUID> {
    List<TransportProviderBranch> findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(UUID organizationId, UUID branchId);
    List<TransportProviderBranch> findByOrganizationIdAndProviderIdOrderByEffectiveFromDesc(UUID organizationId, UUID providerId);
    Optional<TransportProviderBranch> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
}
