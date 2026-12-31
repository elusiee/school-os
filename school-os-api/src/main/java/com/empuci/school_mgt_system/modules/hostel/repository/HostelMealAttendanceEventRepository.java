package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelMealAttendanceEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelMealAttendanceEventRepository extends JpaRepository<HostelMealAttendanceEvent, UUID> {
    List<HostelMealAttendanceEvent> findByOrganizationIdAndBranchIdAndServiceDateOrderByRecordedAtDesc(
            UUID organizationId, UUID branchId, LocalDate serviceDate);
    Optional<HostelMealAttendanceEvent> findByOrganizationIdAndBranchIdAndStudentProfileIdAndMealScheduleIdAndServiceDate(
            UUID organizationId, UUID branchId, UUID studentProfileId, UUID mealScheduleId, LocalDate serviceDate);
}
