package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportStaffAccessLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TransportStaffAccessLogRepository extends JpaRepository<TransportStaffAccessLog, UUID> {
    List<TransportStaffAccessLog> findByOrganizationIdAndStaffProfileIdOrderByRecordedAtDesc(UUID organizationId, UUID staffProfileId);
}
