package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentCandidateRepository extends JpaRepository<AssessmentCandidate, UUID> {
    List<AssessmentCandidate> findBySessionId(UUID sessionId);
    List<AssessmentCandidate> findBySessionIdAndIncludedTrue(UUID sessionId);
    Optional<AssessmentCandidate> findBySessionIdAndStudentProfileId(UUID sessionId, UUID studentProfileId);
    Optional<AssessmentCandidate> findByIdAndSessionIdAndIncludedTrue(UUID id, UUID sessionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select c from AssessmentCandidate c
        where c.session.id = :sessionId
          and c.id = :candidateId
        """)
    Optional<AssessmentCandidate> findForManualCheckIn(
            @Param("sessionId") UUID sessionId, @Param("candidateId") UUID candidateId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select c from AssessmentCandidate c
        where c.session.id = :sessionId
          and c.studentProfile.id = :studentProfileId
        """)
    Optional<AssessmentCandidate> findForCheckIn(
            @Param("sessionId") UUID sessionId, @Param("studentProfileId") UUID studentProfileId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select c from AssessmentCandidate c
        join c.session s
        join s.version v
        join v.assessment a
        where s.id = :sessionId
          and c.id = :candidateId
          and c.included = true
          and a.organization.id = :organizationId
          and a.branch.id = :branchId
        """)
    Optional<AssessmentCandidate> findForAttemptPolicy(
            @Param("sessionId") UUID sessionId,
            @Param("candidateId") UUID candidateId,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId);

    long countBySessionIdAndIncludedTrue(UUID sessionId);

    @EntityGraph(attributePaths = {"session", "session.version", "session.version.assessment", "studentProfile"})
    @Query("""
        select c from AssessmentCandidate c
        where c.studentProfile.id = :studentId
          and c.included = true
          and c.session.version.status = com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus.PUBLISHED
        order by c.session.assessmentDate asc, c.session.startTime asc
        """)
    List<AssessmentCandidate> findPublishedForStudent(@Param("studentId") UUID studentId);

    @EntityGraph(attributePaths = {"session", "session.version", "session.version.assessment", "session.subject", "session.venue", "studentProfile"})
    @Query("""
        select distinct c from AssessmentCandidate c
        where c.session.id = :sessionId
        order by c.studentProfile.lastName asc, c.studentProfile.firstName asc
        """)
    List<AssessmentCandidate> findDetailedBySessionId(@Param("sessionId") UUID sessionId);

    @Query("""
        select c from AssessmentCandidate c
          join fetch c.session s
          join fetch s.version v
          join fetch v.assessment a
          join fetch c.studentProfile sp
        where v.id = :versionId
        """)
    List<AssessmentCandidate> findByVersionId(@Param("versionId") UUID versionId);

    @Query("""
        select c from AssessmentCandidate c
          join fetch c.session s
          join fetch s.subject
        where s.id = :sessionId
          and c.included = true
        """)
    List<AssessmentCandidate> findIncludedBySessionId(@Param("sessionId") UUID sessionId);

    @Query("""
        select c from AssessmentCandidate c
          join fetch c.session s
          join fetch s.version v
          join fetch v.assessment a
          join fetch c.studentProfile sp
        where a.branch.id = :branchId
          and v.status = com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus.PUBLISHED
          and s.assessmentDate between :from and :to
          and a.id <> :excludeAssessmentId
          and c.included = true
        """)
    List<AssessmentCandidate> findPublishedForBranchBetweenExcludingAssessment(
            @Param("branchId") UUID branchId,
            @Param("from") java.time.LocalDate from, @Param("to") java.time.LocalDate to,
            @Param("excludeAssessmentId") UUID excludeAssessmentId);
}
