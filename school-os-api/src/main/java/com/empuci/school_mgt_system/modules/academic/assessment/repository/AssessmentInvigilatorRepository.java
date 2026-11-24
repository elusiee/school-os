package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssessmentInvigilatorRepository extends JpaRepository<AssessmentInvigilator, UUID> {
    List<AssessmentInvigilator> findBySessionId(UUID sessionId);
    Optional<AssessmentInvigilator> findByIdAndSessionId(UUID id, UUID sessionId);
    Optional<AssessmentInvigilator> findBySessionIdAndUserId(UUID sessionId, UUID userId);

    @EntityGraph(attributePaths = {"session", "session.version", "session.version.assessment", "session.subject", "session.venue", "session.classSections", "session.classSections.classSection"})
    @Query("""
        select i from AssessmentInvigilator i
        where i.user.id = :userId
          and i.session.version.status = com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus.PUBLISHED
        order by i.session.assessmentDate asc, i.session.startTime asc
        """)
    List<AssessmentInvigilator> findPublishedForUser(@Param("userId") UUID userId);

    @Query("""
        select i from AssessmentInvigilator i
          join fetch i.session s
          join fetch s.version v
          join fetch v.assessment a
          join fetch i.user u
        where v.id = :versionId
        """)
    List<AssessmentInvigilator> findByVersionId(@Param("versionId") UUID versionId);
}
