package com.empuci.school_mgt_system.modules.grading.repository;

import com.empuci.school_mgt_system.common.repository.BranchScopedRepository;
import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentSearchCriteria;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;
import jakarta.persistence.LockModeType;

public interface AssessmentConfigRepository extends BranchScopedRepository<AssessmentConfig, UUID>, JpaSpecificationExecutor<AssessmentConfig> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"term", "subject", "classes", "academicSession"})
    @Query("SELECT c FROM AssessmentConfig c WHERE c.id = :configId")
    java.util.Optional<AssessmentConfig> findForUpdateById(@Param("configId") UUID configId);

    @Query("SELECT a FROM AssessmentConfig a WHERE a.branch.id = :branchId AND a.term.id = :termId AND a.classes.id = :classId AND a.subject.id = :subjectId")
    List<AssessmentConfig> findByBranchIdAndTermIdAndClassIdAndSubjectId(
            @Param("branchId") UUID branchId, @Param("termId") UUID termId,
            @Param("classId") UUID classId, @Param("subjectId") UUID subjectId);

    @Query("SELECT a FROM AssessmentConfig a WHERE a.branch.id = :branchId AND a.term.id = :termId AND a.classes.id = :classId AND a.subject IS NULL")
    List<AssessmentConfig> findByBranchIdAndTermIdAndClassIdAndSubjectIdIsNull(
            @Param("branchId") UUID branchId, @Param("termId") UUID termId, @Param("classId") UUID classId);

    @Query("SELECT a FROM AssessmentConfig a WHERE a.branch.id = :branchId AND a.classes.id = :classId AND a.subject.id = :subjectId AND a.academicSession.id = :academicSessionId AND a.term.id = :termId AND a.isLocked = false")
    List<AssessmentConfig> findByBranchIdAndClassIdAndSubjectIdAndAcademicSessionIdAndTermIdAndIsLockedFalse(
            @Param("branchId") UUID branchId, @Param("classId") UUID classId,
            @Param("subjectId") UUID subjectId, @Param("academicSessionId") UUID academicSessionId,
            @Param("termId") UUID termId);

    // 🎯 Allows a localized branch site or staff member to fetch all active configs running on their campus
    List<AssessmentConfig> findByBranchId(UUID branchId);

    // AssessmentConfigRepository
    List<AssessmentConfig> findBySubjectIdAndTermId(UUID subjectId, UUID termId);

    @Query("""
        select c from AssessmentConfig c
        left join c.classes cl
        where c.subject.id = :subjectId
          and c.term.id = :termId
          and c.branch.id = :branchId
          and (cl is null or cl.id = :classId)
        order by c.sequence asc
    """)
    List<AssessmentConfig> findForSubjectSheet(@Param("subjectId") UUID subjectId,
                                               @Param("termId") UUID termId,
                                               @Param("branchId") UUID branchId,
                                               @Param("classId") UUID classId);

    @Query("""
    SELECT a FROM AssessmentConfig a
    WHERE a.branch.id = :branchId
      AND a.term.id = :termId
      AND a.classes.id = :classId
      AND a.subject IS NOT NULL
    ORDER BY a.sequence ASC
""")
    List<AssessmentConfig> findSubjectConfigsByBranchIdAndTermIdAndClassId(
            @Param("branchId") UUID branchId,
            @Param("termId") UUID termId,
            @Param("classId") UUID classId);
}