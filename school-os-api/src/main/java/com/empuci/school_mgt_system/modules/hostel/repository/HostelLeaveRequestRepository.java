package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelLeaveRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HostelLeaveRequestRepository extends JpaRepository<HostelLeaveRequest, UUID> {
    List<HostelLeaveRequest> findByOrganizationIdAndBranchIdOrderByExpectedDepartureAtDesc(
            UUID organizationId, UUID branchId);
    List<HostelLeaveRequest> findByOrganizationIdAndBranchIdAndStatusOrderByExpectedDepartureAtDesc(
            UUID organizationId, UUID branchId, HostelLeaveRequest.Status status);
    List<HostelLeaveRequest> findByOrganizationIdAndStudentProfileIdOrderByExpectedDepartureAtDesc(
            UUID organizationId, UUID studentProfileId);
    Optional<HostelLeaveRequest> findByIdAndOrganizationIdAndBranchId(UUID id, UUID organizationId, UUID branchId);

    @Query("""
        SELECT COUNT(l) > 0 FROM HostelLeaveRequest l
        WHERE l.organizationId = :organizationId
          AND l.branchId = :branchId
          AND l.studentProfileId = :studentId
          AND l.status = com.empuci.school_mgt_system.modules.hostel.entity.HostelLeaveRequest$Status.APPROVED
          AND l.expectedDepartureAt <= :endAt
          AND l.expectedReturnAt >= :startAt
        """)
    boolean hasApprovedLeaveOverlapping(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("studentId") UUID studentId,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt
    );
}
