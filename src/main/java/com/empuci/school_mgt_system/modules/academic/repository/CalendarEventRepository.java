package com.empuci.school_mgt_system.modules.academic.repository;

import com.empuci.school_mgt_system.modules.academic.entity.CalendarEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Repository
public interface CalendarEventRepository extends JpaRepository<CalendarEvent, UUID> {

    List<CalendarEvent> findByOrganizationId(UUID organizationId);
    java.util.Optional<CalendarEvent> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"organization", "branch"})
    @Query("select c from CalendarEvent c where c.organization.id = :orgId " +
            "and (:branchId is null or c.branch is null or c.branch.id = :branchId)")
    List<CalendarEvent> findVisibleEvents(@Param("orgId") UUID orgId, @Param("branchId") UUID branchId);

    // Dynamic verification mapping query block to identify active emergency or planned breaks on a specific day
    @Query("SELECT COUNT(c) > 0 FROM CalendarEvent c WHERE c.organization.id = :orgId " +
            "AND (:date BETWEEN c.startDate AND c.endDate) " +
            "AND (c.branch IS NULL OR c.branch.id = :branchId) " +
            "AND c.isSchoolClosed = true")
    boolean isSchoolClosedOnDate(
            @Param("orgId") UUID orgId,
            @Param("branchId") UUID branchId,
            @Param("date") LocalDate date
    );
}
