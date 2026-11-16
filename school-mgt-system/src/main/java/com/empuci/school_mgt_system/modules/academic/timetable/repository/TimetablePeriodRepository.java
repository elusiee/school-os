package com.empuci.school_mgt_system.modules.academic.timetable.repository;

import com.empuci.school_mgt_system.modules.academic.timetable.entity.TimetablePeriod;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TimetablePeriodRepository extends JpaRepository<TimetablePeriod, UUID> {
    List<TimetablePeriod> findByBranchIdOrderBySequenceAsc(UUID branchId);
    List<TimetablePeriod> findByBranchIdAndIsActiveTrueOrderBySequenceAsc(UUID branchId);
    Optional<TimetablePeriod> findByIdAndBranchId(UUID id, UUID branchId);
    Optional<TimetablePeriod> findByIdAndOrganizationId(UUID id, UUID organizationId);
    boolean existsByBranchIdAndSequence(UUID branchId, Integer sequence);
    boolean existsByBranchIdAndSequenceAndIdNot(UUID branchId, Integer sequence, UUID id);
}
