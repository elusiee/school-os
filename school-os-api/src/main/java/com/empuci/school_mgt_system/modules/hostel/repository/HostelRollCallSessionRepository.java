package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelRollCallSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelRollCallSessionRepository extends JpaRepository<HostelRollCallSession, UUID> {
    List<HostelRollCallSession> findByOrganizationIdAndBranchIdOrderBySessionDateDescCreatedAtDesc(
            UUID organizationId, UUID branchId);
    List<HostelRollCallSession> findByOrganizationIdAndBranchIdAndSessionDateOrderByCreatedAtDesc(
            UUID organizationId, UUID branchId, LocalDate sessionDate);
    Optional<HostelRollCallSession> findByIdAndOrganizationIdAndBranchId(
            UUID id, UUID organizationId, UUID branchId);
}
