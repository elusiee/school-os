package com.empuci.school_mgt_system.modules.legal.repository;

import com.empuci.school_mgt_system.modules.legal.entity.DataSubjectRequest;
import com.empuci.school_mgt_system.modules.legal.enums.RequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface DataSubjectRequestRepository extends JpaRepository<DataSubjectRequest, UUID> {

    @Query(value = "SELECT nextval('data_subject_request_seq')", nativeQuery = true)
    long nextSequence();

    long countByRequesterEmailIgnoreCaseAndCreatedAtAfter(String email, Instant after);

    Page<DataSubjectRequest> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<DataSubjectRequest> findAllByStatusOrderByCreatedAtDesc(RequestStatus status, Pageable pageable);

    /** Open requests past their due date. */
    @Query("""
    SELECT r FROM DataSubjectRequest r
    WHERE r.status IN (com.empuci.school_mgt_system.modules.legal.enums.RequestStatus.RECEIVED,
                       com.empuci.school_mgt_system.modules.legal.enums.RequestStatus.IN_REVIEW,
                       com.empuci.school_mgt_system.modules.legal.enums.RequestStatus.FORWARDED_TO_SCHOOL)
      AND r.dueAt < :now
    ORDER BY r.dueAt ASC
    """)
    Page<DataSubjectRequest> findOverdue(@Param("now") Instant now, Pageable pageable);
}
