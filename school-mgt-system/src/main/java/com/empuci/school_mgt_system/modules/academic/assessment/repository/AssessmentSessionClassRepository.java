package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssessmentSessionClassRepository extends JpaRepository<AssessmentSessionClass, UUID> {
    List<AssessmentSessionClass> findBySessionId(UUID sessionId);
    void deleteBySessionId(UUID sessionId);
}
