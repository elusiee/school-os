package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelRollCallEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelRollCallEntryRepository extends JpaRepository<HostelRollCallEntry, UUID> {
    List<HostelRollCallEntry> findByOrganizationIdAndBranchIdAndSessionIdOrderByCreatedAtAsc(
            UUID organizationId, UUID branchId, UUID sessionId);
    Optional<HostelRollCallEntry> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
    Optional<HostelRollCallEntry> findByOrganizationIdAndBranchIdAndSessionIdAndStudentProfileId(
            UUID organizationId, UUID branchId, UUID sessionId, UUID studentProfileId);
}
