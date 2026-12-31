package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportStaffHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TransportStaffHistoryRepository extends JpaRepository<TransportStaffHistory, UUID> {
    List<TransportStaffHistory> findByOrganizationIdAndStaffProfileIdOrderByRecordedAtDesc(UUID organizationId, UUID staffProfileId);
}
