package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportServiceCalendar;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportServiceCalendarRepository extends JpaRepository<TransportServiceCalendar, UUID> {
    List<TransportServiceCalendar> findByOrganizationIdAndBranchIdOrderByNameAsc(UUID organizationId, UUID branchId);
    Optional<TransportServiceCalendar> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    boolean existsByOrganizationIdAndBranchIdAndCodeIgnoreCase(UUID organizationId, UUID branchId, String code);
}
