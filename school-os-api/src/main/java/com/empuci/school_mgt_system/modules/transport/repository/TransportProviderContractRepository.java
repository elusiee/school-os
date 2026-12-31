package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportProviderContract;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportProviderContractRepository extends JpaRepository<TransportProviderContract, UUID> {
    List<TransportProviderContract> findByOrganizationIdAndProviderIdOrderByEffectiveFromDesc(UUID organizationId, UUID providerId);
    Optional<TransportProviderContract> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
