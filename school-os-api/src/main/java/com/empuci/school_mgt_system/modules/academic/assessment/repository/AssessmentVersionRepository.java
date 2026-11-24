package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentVersionRepository extends JpaRepository<AssessmentVersion, UUID> {

    List<AssessmentVersion> findByAssessmentIdOrderByVersionNumberDesc(UUID assessmentId);

    Optional<AssessmentVersion> findByIdAndAssessmentId(UUID id, UUID assessmentId);

    Optional<AssessmentVersion> findFirstByAssessmentIdAndStatusOrderByVersionNumberDesc(
            UUID assessmentId, AssessmentVersionStatus status);

    boolean existsByAssessmentIdAndStatus(UUID assessmentId, AssessmentVersionStatus status);

    @Query("select coalesce(max(v.versionNumber), 0) from AssessmentVersion v where v.assessment.id = :assessmentId")
    int findMaxVersionNumber(@Param("assessmentId") UUID assessmentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from AssessmentVersion v where v.id = :id")
    Optional<AssessmentVersion> findForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {
            "sessions", "sessions.subject", "sessions.venue",
            "sessions.classSections", "sessions.classSections.classSection",
            "sessions.candidates", "sessions.candidates.studentProfile",
            "sessions.invigilators", "sessions.invigilators.user"
    })
    @Query("select v from AssessmentVersion v where v.id = :id")
    Optional<AssessmentVersion> findWithSessionsById(@Param("id") UUID id);

    Optional<AssessmentVersion> findFirstByAssessmentIdOrderByVersionNumberDesc(UUID assessmentId);

    @EntityGraph(attributePaths = {"assessment", "assessment.branch", "assessment.term"})
    @Query("""
        select distinct v from AssessmentVersion v
        where v.assessment.branch.id = :branchId
          and v.status = com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus.PUBLISHED
        order by v.publishedAt desc
        """)
    List<AssessmentVersion> findPublishedByBranch(@Param("branchId") UUID branchId);

    @Query("""
        select count(v) from AssessmentVersion v
        where v.assessment.id = :assessmentId
          and v.status in (com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus.PUBLISHED,
                           com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus.SUPERSEDED)
        """)
    long countHistoricallyPublished(@Param("assessmentId") UUID assessmentId);
}
