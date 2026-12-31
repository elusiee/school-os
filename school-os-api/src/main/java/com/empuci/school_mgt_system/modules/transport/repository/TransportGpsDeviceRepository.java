package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportGpsDevice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportGpsDeviceRepository extends JpaRepository<TransportGpsDevice, UUID> {
    List<TransportGpsDevice> findByOrganizationIdOrderByLabelAsc(UUID organizationId);
    Optional<TransportGpsDevice> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
