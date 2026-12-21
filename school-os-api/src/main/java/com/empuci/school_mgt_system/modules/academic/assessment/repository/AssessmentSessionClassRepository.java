package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface AssessmentSessionClassRepository extends JpaRepository<AssessmentSessionClass, UUID> {
    List<AssessmentSessionClass> findBySessionId(UUID sessionId);
    void deleteBySessionId(UUID sessionId);

    @Query("""
            select count(distinct assessment.id)
            from AssessmentSessionClass mapping
            join mapping.session scheduledSession
            join scheduledSession.version version
            join version.assessment assessment
            where mapping.assessmentConfig.id = :configId
              and assessment.id <> :assessmentId
            """)
    long countOtherAssessmentsForConfig(@Param("configId") UUID configId,
                                        @Param("assessmentId") UUID assessmentId);
}
