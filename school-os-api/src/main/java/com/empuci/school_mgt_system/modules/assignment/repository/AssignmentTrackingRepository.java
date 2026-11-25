package com.empuci.school_mgt_system.modules.assignment.repository;

import com.empuci.school_mgt_system.modules.assignment.entity.AssignmentTracking;
import com.empuci.school_mgt_system.modules.assignment.enums.TrackingStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssignmentTrackingRepository extends JpaRepository<AssignmentTracking, UUID> {

    Optional<AssignmentTracking> findByAssignmentIdAndStudentProfileId(UUID assignmentId, UUID studentProfileId);

    @EntityGraph(attributePaths = {"studentProfile", "studentProfile.currentClassSection"})
    List<AssignmentTracking> findByAssignmentId(UUID assignmentId);

    long countByAssignmentId(UUID assignmentId);

    long countByAssignmentIdAndStatus(UUID assignmentId, TrackingStatus status);

    @Query("select avg(t.awardedScore) from AssignmentTracking t where t.assignment.id = :assignmentId and t.awardedScore is not null")
    BigDecimal averageAwardedScore(@Param("assignmentId") UUID assignmentId);
}
