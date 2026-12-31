package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportRouteHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TransportRouteHistoryRepository extends JpaRepository<TransportRouteHistory, UUID> {
    List<TransportRouteHistory> findByOrganizationIdAndBranchIdAndRouteIdOrderByRecordedAtDesc(
            UUID organizationId, UUID branchId, UUID routeId);
}
