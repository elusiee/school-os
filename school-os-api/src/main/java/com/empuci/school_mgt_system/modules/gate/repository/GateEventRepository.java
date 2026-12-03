package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.GateEvent;
import com.empuci.school_mgt_system.modules.gate.dto.response.GateReconciliationItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface GateEventRepository extends JpaRepository<GateEvent, UUID> {

    java.util.Optional<GateEvent> findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDesc(
            UUID organizationId, UUID branchId, UUID studentProfileId);

    java.util.Optional<GateEvent> findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDescRecordedAtDesc(
            UUID organizationId, UUID branchId, UUID studentProfileId);

    @Query(value = """
        SELECT new com.empuci.school_mgt_system.modules.gate.dto.response.GateReconciliationItem(
            student.id, student.firstName, student.lastName, student.admissionNumber,
            section.name, event.eventTime, location.id)
        FROM GateEvent event
        JOIN event.studentProfile student
        LEFT JOIN student.currentClassSection section
        LEFT JOIN event.gateLocation location
        WHERE event.organization.id = :organizationId
          AND event.branch.id = :branchId
          AND event.eventType = com.empuci.school_mgt_system.modules.gate.enums.GateEventType.ARRIVAL
          AND event.eventTime < :dayStart
          AND NOT EXISTS (
              SELECT newer.id FROM GateEvent newer
              WHERE newer.organization.id = :organizationId
                AND newer.branch.id = :branchId
                AND newer.studentProfile.id = student.id
                AND (newer.eventTime > event.eventTime OR
                     (newer.eventTime = event.eventTime AND newer.recordedAt > event.recordedAt))
          )
          AND (:search IS NULL OR LOWER(COALESCE(student.firstName, '')) LIKE :search
               OR LOWER(COALESCE(student.lastName, '')) LIKE :search
               OR LOWER(CONCAT(COALESCE(student.firstName, ''), ' ', COALESCE(student.lastName, ''))) LIKE :search
               OR LOWER(COALESCE(student.admissionNumber, '')) LIKE :search)
          AND (:classSectionId IS NULL OR section.id = :classSectionId)
        ORDER BY event.eventTime ASC
        """,
        countQuery = """
        SELECT COUNT(event.id)
        FROM GateEvent event
        JOIN event.studentProfile student
        LEFT JOIN student.currentClassSection section
        WHERE event.organization.id = :organizationId
          AND event.branch.id = :branchId
          AND event.eventType = com.empuci.school_mgt_system.modules.gate.enums.GateEventType.ARRIVAL
          AND event.eventTime < :dayStart
          AND NOT EXISTS (
              SELECT newer.id FROM GateEvent newer
              WHERE newer.organization.id = :organizationId
                AND newer.branch.id = :branchId
                AND newer.studentProfile.id = student.id
                AND (newer.eventTime > event.eventTime OR
                     (newer.eventTime = event.eventTime AND newer.recordedAt > event.recordedAt))
          )
          AND (:search IS NULL OR LOWER(COALESCE(student.firstName, '')) LIKE :search
               OR LOWER(COALESCE(student.lastName, '')) LIKE :search
               OR LOWER(CONCAT(COALESCE(student.firstName, ''), ' ', COALESCE(student.lastName, ''))) LIKE :search
               OR LOWER(COALESCE(student.admissionNumber, '')) LIKE :search)
          AND (:classSectionId IS NULL OR section.id = :classSectionId)
        """)
    Page<GateReconciliationItem> findOpenArrivalsBeforeDay(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("dayStart") Instant dayStart,
            @Param("search") String search,
            @Param("classSectionId") UUID classSectionId,
            Pageable pageable);

    Page<GateEvent> findByOrganizationIdAndBranchIdAndStudentProfileIdAndEventTimeGreaterThanEqualAndEventTimeLessThanOrderByEventTimeDesc(
            UUID organizationId, UUID branchId, UUID studentProfileId, Instant from, Instant to, Pageable pageable);

    @Query(value = """
        SELECT e FROM GateEvent e
        LEFT JOIN e.studentProfile.currentClassSection section
        WHERE e.organization.id = :organizationId
          AND e.branch.id = :branchId
          AND e.eventType = com.empuci.school_mgt_system.modules.gate.enums.GateEventType.ARRIVAL
          AND NOT EXISTS (
              SELECT newer.id FROM GateEvent newer
              WHERE newer.organization.id = :organizationId
                AND newer.branch.id = :branchId
                AND newer.studentProfile.id = e.studentProfile.id
                AND (newer.eventTime > e.eventTime OR
                     (newer.eventTime = e.eventTime AND newer.recordedAt > e.recordedAt))
          )
          AND (:search IS NULL OR LOWER(COALESCE(e.studentProfile.firstName, '')) LIKE :search
               OR LOWER(COALESCE(e.studentProfile.lastName, '')) LIKE :search
               OR LOWER(CONCAT(COALESCE(e.studentProfile.firstName, ''), ' ', COALESCE(e.studentProfile.lastName, ''))) LIKE :search
               OR LOWER(COALESCE(e.studentProfile.admissionNumber, '')) LIKE :search)
          AND (:classSectionId IS NULL OR section.id = :classSectionId)
          AND e.eventTime >= :arrivalFrom
          AND e.eventTime < :arrivalTo
        ORDER BY e.eventTime DESC
        """,
        countQuery = """
        SELECT COUNT(e.id) FROM GateEvent e
        LEFT JOIN e.studentProfile.currentClassSection section
        WHERE e.organization.id = :organizationId
          AND e.branch.id = :branchId
          AND e.eventType = com.empuci.school_mgt_system.modules.gate.enums.GateEventType.ARRIVAL
          AND NOT EXISTS (
              SELECT newer.id FROM GateEvent newer
              WHERE newer.organization.id = :organizationId
                AND newer.branch.id = :branchId
                AND newer.studentProfile.id = e.studentProfile.id
                AND (newer.eventTime > e.eventTime OR
                     (newer.eventTime = e.eventTime AND newer.recordedAt > e.recordedAt))
          )
          AND (:search IS NULL OR LOWER(COALESCE(e.studentProfile.firstName, '')) LIKE :search
               OR LOWER(COALESCE(e.studentProfile.lastName, '')) LIKE :search
               OR LOWER(CONCAT(COALESCE(e.studentProfile.firstName, ''), ' ', COALESCE(e.studentProfile.lastName, ''))) LIKE :search
               OR LOWER(COALESCE(e.studentProfile.admissionNumber, '')) LIKE :search)
          AND (:classSectionId IS NULL OR section.id = :classSectionId)
          AND e.eventTime >= :arrivalFrom
          AND e.eventTime < :arrivalTo
        """)
    Page<GateEvent> findCurrentCampusPage(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("search") String search,
            @Param("classSectionId") UUID classSectionId,
            @Param("arrivalFrom") Instant arrivalFrom,
            @Param("arrivalTo") Instant arrivalTo,
            Pageable pageable);

    @Query(value = """
        SELECT e FROM GateEvent e
        LEFT JOIN e.studentProfile.currentClassSection section
        WHERE e.organization.id = :organizationId
          AND e.branch.id = :branchId
          AND e.eventTime >= :from AND e.eventTime < :to
          AND (:eventType IS NULL OR e.eventType = :eventType)
          AND (:method IS NULL OR e.method = :method)
          AND (:studentId IS NULL OR e.studentProfile.id = :studentId)
          AND (:classification IS NULL OR e.classification = :classification)
          AND (:classSectionId IS NULL OR section.id = :classSectionId)
          AND (:search IS NULL OR LOWER(COALESCE(e.studentProfile.firstName, '')) LIKE :search
               OR LOWER(COALESCE(e.studentProfile.lastName, '')) LIKE :search
               OR LOWER(CONCAT(COALESCE(e.studentProfile.firstName, ''), ' ', COALESCE(e.studentProfile.lastName, ''))) LIKE :search
               OR LOWER(COALESCE(e.studentProfile.admissionNumber, '')) LIKE :search)
        ORDER BY e.eventTime DESC
        """,
        countQuery = """
        SELECT COUNT(e.id) FROM GateEvent e
        LEFT JOIN e.studentProfile.currentClassSection section
        WHERE e.organization.id = :organizationId
          AND e.branch.id = :branchId
          AND e.eventTime >= :from AND e.eventTime < :to
          AND (:eventType IS NULL OR e.eventType = :eventType)
          AND (:method IS NULL OR e.method = :method)
          AND (:studentId IS NULL OR e.studentProfile.id = :studentId)
          AND (:classification IS NULL OR e.classification = :classification)
          AND (:classSectionId IS NULL OR section.id = :classSectionId)
          AND (:search IS NULL OR LOWER(COALESCE(e.studentProfile.firstName, '')) LIKE :search
               OR LOWER(COALESCE(e.studentProfile.lastName, '')) LIKE :search
               OR LOWER(CONCAT(COALESCE(e.studentProfile.firstName, ''), ' ', COALESCE(e.studentProfile.lastName, ''))) LIKE :search
               OR LOWER(COALESCE(e.studentProfile.admissionNumber, '')) LIKE :search)
        """)
    Page<GateEvent> searchActivity(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("eventType") com.empuci.school_mgt_system.modules.gate.enums.GateEventType eventType,
            @Param("method") com.empuci.school_mgt_system.modules.gate.enums.GateEventMethod method,
            @Param("studentId") UUID studentId,
            @Param("classification") com.empuci.school_mgt_system.modules.gate.enums.GateClassification classification,
            @Param("classSectionId") UUID classSectionId,
            @Param("search") String search,
            Pageable pageable);

    @Query("""
        SELECT COUNT(DISTINCT e.studentProfile.id) FROM GateEvent e
        WHERE e.organization.id = :organizationId AND e.branch.id = :branchId
          AND e.eventType = :eventType AND e.eventTime >= :from AND e.eventTime < :to
        """)
    long countDistinctStudentsInWindow(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("eventType") com.empuci.school_mgt_system.modules.gate.enums.GateEventType eventType,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("""
        SELECT COUNT(DISTINCT e.studentProfile.id) FROM GateEvent e
        WHERE e.organization.id = :organizationId AND e.branch.id = :branchId
          AND e.eventType IN :eventTypes AND e.eventTime >= :from AND e.eventTime < :to
        """)
    long countDistinctStudentsByTypesInWindow(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("eventTypes") java.util.Collection<com.empuci.school_mgt_system.modules.gate.enums.GateEventType> eventTypes,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("""
        SELECT COUNT(e.id) FROM GateEvent e
        WHERE e.organization.id = :organizationId AND e.branch.id = :branchId
          AND e.eventType = com.empuci.school_mgt_system.modules.gate.enums.GateEventType.EXCEPTIONAL_RELEASE
          AND e.eventTime >= :from AND e.eventTime < :to
        """)
    long countExceptionalReleasesInWindow(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("""
        SELECT e FROM GateEvent e
        WHERE e.organization.id = :organizationId AND e.branch.id = :branchId
          AND e.eventType = com.empuci.school_mgt_system.modules.gate.enums.GateEventType.ARRIVAL
          AND e.classification = com.empuci.school_mgt_system.modules.gate.enums.GateClassification.LATE
          AND e.eventTime >= :from AND e.eventTime < :to
        ORDER BY e.eventTime DESC
        """)
    List<GateEvent> findLateArrivals(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("""
        SELECT COUNT(e.id) FROM GateEvent e
        WHERE e.organization.id = :organizationId AND e.branch.id = :branchId
          AND e.eventType = :eventType AND e.classification = :classification
          AND e.eventTime >= :from AND e.eventTime < :to
        """)
    long countClassificationInWindow(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("eventType") com.empuci.school_mgt_system.modules.gate.enums.GateEventType eventType,
            @Param("classification") com.empuci.school_mgt_system.modules.gate.enums.GateClassification classification,
            @Param("from") Instant from,
            @Param("to") Instant to);
}
