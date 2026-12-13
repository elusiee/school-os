package com.empuci.school_mgt_system.modules.careers.interview.repository;

import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterview;
import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterviewStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerInterviewRepository extends JpaRepository<CareerInterview, UUID> {

    @Query("select i from CareerInterview i where i.id = :id and i.organization.id = :organizationId")
    Optional<CareerInterview> findByIdAndOrganizationId(@Param("id") UUID id, @Param("organizationId") UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from CareerInterview i where i.id = :id and i.organization.id = :organizationId")
    Optional<CareerInterview> findByIdAndOrganizationIdForUpdate(@Param("id") UUID id, @Param("organizationId") UUID organizationId);

    List<CareerInterview> findByApplicationIdOrderByScheduledStartAtDesc(UUID applicationId);

    @Query("select i from CareerInterview i join i.application a where a.candidate.id = :candidateId order by i.scheduledStartAt desc")
    List<CareerInterview> findForCandidate(@Param("candidateId") UUID candidateId);

    @Query("select i from CareerInterview i join i.application a where i.organization.id = :orgId and (:branchId is null or i.branch is null or i.branch.id = :branchId) and i.scheduledStartAt >= :from and i.scheduledStartAt < :to order by i.scheduledStartAt asc")
    List<CareerInterview> findSchoolWindow(@Param("orgId") UUID orgId, @Param("branchId") UUID branchId, @Param("from") Instant from, @Param("to") Instant to);

    @Query(value = """
        select * from career_interview i
        where i.status in (:statuses)
          and i.scheduled_start_at between :from and :to
          and (i.reminder_status is null or i.reminder_status in ('NOT_SENT','FAILED_RETRYABLE')
               or (i.reminder_status = 'CLAIMED' and i.reminder_claimed_at < :claimedBefore))
          and (i.reminder_sent_at is null)
          and i.superseded_by_interview_id is null
        order by i.scheduled_start_at asc
        limit 25
        for update skip locked
        """, nativeQuery = true)
    List<CareerInterview> claimDueForReminder(@Param("statuses") List<String> statuses, @Param("from") Instant from, @Param("to") Instant to, @Param("claimedBefore") Instant claimedBefore);
}
