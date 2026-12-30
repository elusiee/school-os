package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentDeviceLease;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentDeviceLeaseStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentDeviceLeaseRepository extends JpaRepository<AssessmentDeviceLease, UUID> {

    boolean existsByComputerIdAndStatusNot(UUID computerId, AssessmentDeviceLeaseStatus status);
    boolean existsByCandidateIdAndStatusNot(UUID candidateId, AssessmentDeviceLeaseStatus status);
    boolean existsByOrganizationIdAndAccessCodeHashAndStatusAndAccessCodeExpiresAtAfter(
            UUID organizationId,
            String accessCodeHash,
            AssessmentDeviceLeaseStatus status,
            java.time.OffsetDateTime accessCodeExpiresAt);

    @EntityGraph(attributePaths = {
            "computer", "candidate", "candidate.studentProfile", "session",
            "session.version", "session.version.assessment"
    })
    List<AssessmentDeviceLease> findBySessionIdAndStatusNot(
            UUID sessionId, AssessmentDeviceLeaseStatus status);

    @EntityGraph(attributePaths = {
            "computer", "candidate", "candidate.studentProfile", "session",
            "session.version", "session.version.assessment"
    })
    List<AssessmentDeviceLease> findByComputerIdInAndStatusNot(
            List<UUID> computerIds, AssessmentDeviceLeaseStatus status);

    @EntityGraph(attributePaths = {"computer", "candidate", "candidate.studentProfile", "session"})
    Optional<AssessmentDeviceLease> findFirstByComputerIdAndStatusNotOrderByAssignedAtDesc(
            UUID computerId, AssessmentDeviceLeaseStatus status);

    @EntityGraph(attributePaths = {"computer", "computer.venue", "candidate", "session"})
    Optional<AssessmentDeviceLease> findFirstBySessionIdAndCandidate_IdAndStatusNotOrderByAssignedAtDesc(
            UUID sessionId, UUID candidateId, AssessmentDeviceLeaseStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select l from AssessmentDeviceLease l
        where l.id = :id and l.organizationId = :organizationId and l.branchId = :branchId
        """)
    Optional<AssessmentDeviceLease> findForUpdate(
            @Param("id") UUID id,
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select l from AssessmentDeviceLease l
        where l.computer.id = :computerId and l.status <> :released
        """)
    Optional<AssessmentDeviceLease> findActiveForComputer(
            @Param("computerId") UUID computerId,
            @Param("released") AssessmentDeviceLeaseStatus released);

    Optional<AssessmentDeviceLease> findFirstByComputerIdAndStatusOrderByAssignedAtDesc(
            UUID computerId, AssessmentDeviceLeaseStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select l from AssessmentDeviceLease l
        where l.computer.id = :computerId
          and l.submissionReference = :submissionReference
          and l.status in :statuses
        order by l.assignedAt desc
        """)
    Optional<AssessmentDeviceLease> findCleanupLeaseForUpdate(
            @Param("computerId") UUID computerId,
            @Param("submissionReference") UUID submissionReference,
            @Param("statuses") List<AssessmentDeviceLeaseStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select l from AssessmentDeviceLease l
        where l.candidate.id = :candidateId and l.status <> :released
        """)
    Optional<AssessmentDeviceLease> findActiveForCandidate(
            @Param("candidateId") UUID candidateId,
            @Param("released") AssessmentDeviceLeaseStatus released);
}
