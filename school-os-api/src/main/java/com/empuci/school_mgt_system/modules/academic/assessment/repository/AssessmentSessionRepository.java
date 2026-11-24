package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentSessionRepository extends JpaRepository<AssessmentSession, UUID> {

    List<AssessmentSession> findByVersionIdOrderByAssessmentDateAscStartTimeAsc(UUID versionId);

    Optional<AssessmentSession> findByIdAndVersionId(UUID id, UUID versionId);

    List<AssessmentSession> findByVersionIdInOrderByAssessmentDateAscStartTimeAsc(List<UUID> versionIds);

    @EntityGraph(attributePaths = {
            "subject", "venue", "classSections", "classSections.classSection",
            "candidates", "candidates.studentProfile", "invigilators", "invigilators.user"
    })
    @Query("select s from AssessmentSession s where s.id = :id")
    Optional<AssessmentSession> findDetailedById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {
            "version", "version.assessment", "subject", "venue",
            "classSections", "classSections.classSection",
            "candidates", "candidates.studentProfile", "invigilators", "invigilators.user"
    })
    @Query("""
        select distinct s from AssessmentSession s
          join s.version v
          join v.assessment a
        where a.branch.id = :branchId
          and a.term.id = :termId
          and v.status = com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus.PUBLISHED
          and s.assessmentDate between :from and :to
        order by s.assessmentDate asc, s.startTime asc
        """)
    List<AssessmentSession> findPublishedForBranchTermBetween(
            @Param("branchId") UUID branchId, @Param("termId") UUID termId,
            @Param("from") LocalDate from, @Param("to") LocalDate to);

    @EntityGraph(attributePaths = {
            "subject", "venue", "classSections", "classSections.classSection",
            "candidates", "candidates.studentProfile", "invigilators", "invigilators.user"
    })
    @Query("""
        select distinct s from AssessmentSession s
          join s.version v
          join v.assessment a
        where v.id = :versionId
        order by s.assessmentDate asc, s.startTime asc
        """)
    List<AssessmentSession> findDetailedByVersionId(@Param("versionId") UUID versionId);

    @EntityGraph(attributePaths = {
            "version", "version.assessment", "subject", "venue",
            "classSections", "classSections.classSection",
            "candidates", "candidates.studentProfile",
            "invigilators", "invigilators.user"
    })
    @Query("""
        select distinct s from AssessmentSession s
          join s.version v
          join v.assessment a
        where a.branch.id = :branchId
          and v.status = com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus.PUBLISHED
          and v.id <> :excludeVersionId
          and s.assessmentDate between :from and :to
        order by s.assessmentDate asc, s.startTime asc
        """)
    List<AssessmentSession> findPublishedForBranchBetweenExcluding(
            @Param("branchId") UUID branchId,
            @Param("from") LocalDate from, @Param("to") LocalDate to,
            @Param("excludeVersionId") UUID excludeVersionId);

    @EntityGraph(attributePaths = {
            "version", "version.assessment", "subject", "venue",
            "classSections", "classSections.classSection",
            "invigilators", "invigilators.user"
    })
    @Query("""
        select distinct s from AssessmentSession s
          join s.version v
          join v.assessment a
        where a.branch.id = :branchId
          and a.term.id = :termId
          and v.status = com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus.PUBLISHED
          and s.assessmentDate between :from and :to
        order by s.assessmentDate asc, s.startTime asc
        """)
    List<AssessmentSession> findPublishedForPublicView(
            @Param("branchId") UUID branchId, @Param("termId") UUID termId,
            @Param("from") LocalDate from, @Param("to") LocalDate to);

    @EntityGraph(attributePaths = {
            "version", "version.assessment", "subject", "venue",
            "classSections", "classSections.classSection",
            "invigilators", "invigilators.user"
    })
    @Query("""
        select distinct s from AssessmentSession s
          join s.version v
          join v.assessment a
        where a.branch.id = :branchId
          and v.status = com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus.PUBLISHED
          and s.assessmentDate between :from and :to
        order by s.assessmentDate asc, s.startTime asc
        """)
    List<AssessmentSession> findPublishedByBranchBetween(
            @Param("branchId") UUID branchId,
            @Param("from") LocalDate from, @Param("to") LocalDate to);

    List<AssessmentSession> findByVersionIdAndAssessmentDateBetween(
            UUID versionId, LocalDate from, LocalDate to);

    @EntityGraph(attributePaths = {
            "version", "version.assessment", "subject", "venue",
            "classSections", "classSections.classSection",
            "candidates", "candidates.studentProfile",
            "invigilators", "invigilators.user"
    })
    @Query("""
        select distinct s from AssessmentSession s
          join s.version v
          join v.assessment a
          join s.classSections sc
        where a.branch.id = :branchId
          and v.status = com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus.PUBLISHED
          and sc.classSection.id in :sectionIds
          and (:from is null or s.assessmentDate >= :from)
          and (:to is null or s.assessmentDate <= :to)
        order by s.assessmentDate asc, s.startTime asc
        """)
    List<AssessmentSession> findPublishedForClassSectionsBetween(
            @Param("branchId") UUID branchId,
            @Param("sectionIds") List<UUID> sectionIds,
            @Param("from") LocalDate from, @Param("to") LocalDate to);

    long countByVersionId(UUID versionId);
}
