package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportRouteSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportRouteScheduleRepository extends JpaRepository<TransportRouteSchedule, UUID> {
    List<TransportRouteSchedule> findByOrganizationIdAndBranchIdAndRouteIdOrderByDirectionAscEffectiveFromDesc(
            UUID organizationId, UUID branchId, UUID routeId);
    List<TransportRouteSchedule> findByOrganizationIdAndBranchIdOrderByEffectiveFromDesc(UUID organizationId, UUID branchId);
    Optional<TransportRouteSchedule> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
}
