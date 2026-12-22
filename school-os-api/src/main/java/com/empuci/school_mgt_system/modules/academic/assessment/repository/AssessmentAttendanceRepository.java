package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttendance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentAttendanceRepository extends JpaRepository<AssessmentAttendance, UUID> {
    Optional<AssessmentAttendance> findBySessionIdAndCandidateId(UUID sessionId, UUID candidateId);
    List<AssessmentAttendance> findBySessionIdOrderByOccurredAtDesc(UUID sessionId);
}
