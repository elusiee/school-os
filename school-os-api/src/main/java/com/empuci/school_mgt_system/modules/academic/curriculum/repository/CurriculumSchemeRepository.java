package com.empuci.school_mgt_system.modules.academic.curriculum.repository;

import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumScheme;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CurriculumSchemeRepository extends JpaRepository<CurriculumScheme, UUID> {

    boolean existsByOrganizationIdAndAcademicSessionIdAndTermIdAndClassIdAndSubjectIdAndArchivedAtIsNull(
            UUID organizationId, UUID academicSessionId, UUID termId, UUID classId, UUID subjectId);

    @Query("""
            select s from CurriculumScheme s
            where s.organizationId = :organizationId
              and s.archivedAt is null
              and (:sessionId is null or s.academicSessionId = :sessionId)
              and (:termId is null or s.termId = :termId)
              and (:classId is null or s.classId = :classId)
              and (:subjectId is null or s.subjectId = :subjectId)
            order by s.academicSessionId desc, s.termId, s.classId, s.subjectId
            """)
    List<CurriculumScheme> findActive(
            @Param("organizationId") UUID organizationId,
            @Param("sessionId") UUID sessionId,
            @Param("termId") UUID termId,
            @Param("classId") UUID classId,
            @Param("subjectId") UUID subjectId);

    Optional<CurriculumScheme> findByIdAndOrganizationIdAndArchivedAtIsNull(UUID id, UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select s from CurriculumScheme s
            where s.id = :id and s.organizationId = :organizationId and s.archivedAt is null
            """)
    Optional<CurriculumScheme> lockActive(
            @Param("id") UUID id,
            @Param("organizationId") UUID organizationId);
}
