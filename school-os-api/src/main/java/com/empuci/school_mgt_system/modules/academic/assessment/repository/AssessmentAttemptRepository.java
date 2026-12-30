package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttempt;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentAttemptRepository extends JpaRepository<AssessmentAttempt, UUID> {
    Optional<AssessmentAttempt> findByIdAndOrganizationIdAndBranchId(
            UUID id, UUID organizationId, UUID branchId);
    Optional<AssessmentAttempt> findFirstBySessionIdAndCandidateIdAndStatusOrderByAttemptNumberDesc(
            UUID sessionId, UUID candidateId, AssessmentAttemptStatus status);
    Optional<AssessmentAttempt> findFirstBySessionIdAndCandidateIdOrderByAttemptNumberDesc(
            UUID sessionId, UUID candidateId);
    List<AssessmentAttempt> findTop100ByStatusAndDeadlineAtLessThanEqualOrderByDeadlineAtAsc(
            AssessmentAttemptStatus status, java.time.OffsetDateTime deadlineAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select a from AssessmentAttempt a
        where a.session.id = :sessionId
          and a.candidate.id = :candidateId
          and a.status = :status
        order by a.attemptNumber desc
        """)
    Optional<AssessmentAttempt> findActiveForUpdate(
            @Param("sessionId") UUID sessionId,
            @Param("candidateId") UUID candidateId,
            @Param("status") AssessmentAttemptStatus status);
    List<AssessmentAttempt> findBySessionIdAndCandidateIdOrderByAttemptNumberDesc(
            UUID sessionId, UUID candidateId);
    @EntityGraph(attributePaths = "candidate")
    List<AssessmentAttempt> findBySessionIdAndCandidateIdInOrderByAttemptNumberDesc(
            UUID sessionId, List<UUID> candidateIds);
    List<AssessmentAttempt> findBySessionId(UUID sessionId);
    long countBySessionIdAndCandidateId(UUID sessionId, UUID candidateId);
    long countBySessionIdAndCandidateIdAndIsPracticeFalse(UUID sessionId, UUID candidateId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select a from AssessmentAttempt a
        where a.id = :id and a.organizationId = :organizationId and a.branchId = :branchId
        """)
    Optional<AssessmentAttempt> findForUpdate(
            @Param("id") UUID id,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId);
}
