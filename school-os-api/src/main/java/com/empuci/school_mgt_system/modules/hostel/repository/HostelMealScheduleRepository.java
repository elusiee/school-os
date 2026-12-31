package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelMealSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelMealScheduleRepository extends JpaRepository<HostelMealSchedule, UUID> {
    List<HostelMealSchedule> findByOrganizationIdAndBranchIdOrderByStartTimeAsc(UUID organizationId, UUID branchId);
    Optional<HostelMealSchedule> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);
}
