package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportVehicleDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportVehicleDocumentRepository extends JpaRepository<TransportVehicleDocument, UUID> {
    List<TransportVehicleDocument> findByOrganizationIdAndVehicleIdOrderByExpiryDateAsc(UUID organizationId, UUID vehicleId);
    Optional<TransportVehicleDocument> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
}
