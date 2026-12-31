package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportRouteStop;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportRouteStopRepository extends JpaRepository<TransportRouteStop, UUID> {
    List<TransportRouteStop> findByOrganizationIdAndBranchIdAndRouteRevisionIdOrderByStopSequenceAsc(
            UUID organizationId, UUID branchId, UUID routeRevisionId);
    Optional<TransportRouteStop> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
}
