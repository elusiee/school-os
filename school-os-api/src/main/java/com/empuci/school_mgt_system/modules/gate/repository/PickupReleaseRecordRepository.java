package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.PickupReleaseRecord;
import com.empuci.school_mgt_system.modules.gate.dto.response.PickupReleaseReportRow;
import com.empuci.school_mgt_system.modules.gate.enums.PickupReleaseStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

public interface PickupReleaseRecordRepository extends JpaRepository<PickupReleaseRecord, UUID> {
    boolean existsByAuthorization_IdAndStatus(UUID authorizationId, PickupReleaseStatus status);
    boolean existsByAuthorization_IdAndStatusIn(UUID authorizationId, Collection<PickupReleaseStatus> statuses);
    long countByBranchIdAndStatusAndReleaseTimeGreaterThanEqualAndReleaseTimeLessThan(
            UUID branchId, PickupReleaseStatus status, Instant from, Instant to);

    @Query(value = """
        SELECT new com.empuci.school_mgt_system.modules.gate.dto.response.PickupReleaseReportRow(
            r.id, student.id, student.firstName, student.lastName, student.admissionNumber,
            section.name, event.eventType, r.status, r.collectorName,
            authorization.collectorRelationship, r.collectorVerificationMethod, r.releaseMethod,
            r.releaseTime, location.id, staff.id)
        FROM PickupReleaseRecord r
        JOIN r.gateEvent event
        JOIN event.studentProfile student
        LEFT JOIN student.currentClassSection section
        JOIN r.authorization authorization
        LEFT JOIN event.gateLocation location
        LEFT JOIN r.recordingStaff staff
        WHERE r.organization.id = :organizationId
          AND r.branch.id = :branchId
          AND r.releaseTime >= :from AND r.releaseTime < :to
          AND (:status IS NULL OR r.status = :status)
          AND (:classSectionId IS NULL OR section.id = :classSectionId)
          AND (:search IS NULL OR LOWER(COALESCE(student.firstName, '')) LIKE :search
               OR LOWER(COALESCE(student.lastName, '')) LIKE :search
               OR LOWER(CONCAT(COALESCE(student.firstName, ''), ' ', COALESCE(student.lastName, ''))) LIKE :search
               OR LOWER(COALESCE(student.admissionNumber, '')) LIKE :search
               OR LOWER(COALESCE(r.collectorName, '')) LIKE :search)
        ORDER BY r.releaseTime DESC
        """,
        countQuery = """
        SELECT COUNT(r.id)
        FROM PickupReleaseRecord r
        JOIN r.gateEvent event
        JOIN event.studentProfile student
        LEFT JOIN student.currentClassSection section
        WHERE r.organization.id = :organizationId
          AND r.branch.id = :branchId
          AND r.releaseTime >= :from AND r.releaseTime < :to
          AND (:status IS NULL OR r.status = :status)
          AND (:classSectionId IS NULL OR section.id = :classSectionId)
          AND (:search IS NULL OR LOWER(COALESCE(student.firstName, '')) LIKE :search
               OR LOWER(COALESCE(student.lastName, '')) LIKE :search
               OR LOWER(CONCAT(COALESCE(student.firstName, ''), ' ', COALESCE(student.lastName, ''))) LIKE :search
               OR LOWER(COALESCE(student.admissionNumber, '')) LIKE :search
               OR LOWER(COALESCE(r.collectorName, '')) LIKE :search)
        """)
    Page<PickupReleaseReportRow> searchReport(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("status") PickupReleaseStatus status,
            @Param("classSectionId") UUID classSectionId,
            @Param("search") String search,
            Pageable pageable);

    @Query("""
        SELECT r FROM PickupReleaseRecord r
        WHERE r.organization.id = :organizationId
          AND r.authorization.parentUser.id = :parentUserId
          AND r.authorization.studentProfile.id = :studentId
          AND r.releaseTime >= :from AND r.releaseTime < :to
        ORDER BY r.releaseTime DESC
        """)
    java.util.List<PickupReleaseRecord> findParentStudentReleases(
            @Param("organizationId") UUID organizationId,
            @Param("parentUserId") UUID parentUserId,
            @Param("studentId") UUID studentId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);
}
