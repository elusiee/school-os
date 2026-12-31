package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportStaffAssignmentHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TransportStaffAssignmentHistoryRepository extends JpaRepository<TransportStaffAssignmentHistory, UUID> {
    List<TransportStaffAssignmentHistory> findByOrganizationIdAndAssignmentIdOrderByRecordedAtDesc(UUID organizationId, UUID assignmentId);
}
