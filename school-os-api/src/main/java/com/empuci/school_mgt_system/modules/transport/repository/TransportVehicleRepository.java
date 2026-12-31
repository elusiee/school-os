package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportVehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportVehicleRepository extends JpaRepository<TransportVehicle, UUID> {
    List<TransportVehicle> findByOrganizationIdAndHomeBranchIdOrderByRegistrationNumberAsc(UUID organizationId, UUID homeBranchId);
    List<TransportVehicle> findByOrganizationIdOrderByRegistrationNumberAsc(UUID organizationId);
    Optional<TransportVehicle> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<TransportVehicle> findByIdAndOrganizationIdAndHomeBranchId(UUID id, UUID organizationId, UUID homeBranchId);
    boolean existsByOrganizationIdAndRegistrationNumberIgnoreCase(UUID organizationId, String registrationNumber);
}
