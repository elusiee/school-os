package com.empuci.school_mgt_system.modules.academic.questionbank.repository;

import com.empuci.school_mgt_system.modules.academic.questionbank.entity.QuestionBankVersion;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuestionBankVersionRepository extends JpaRepository<QuestionBankVersion, UUID> {

    Optional<QuestionBankVersion> findByIdAndQuestionIdAndOrganizationId(
            UUID id, UUID questionId, UUID organizationId);

    Optional<QuestionBankVersion> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<QuestionBankVersion> findByQuestionIdOrderByVersionNumberDesc(UUID questionId);

    List<QuestionBankVersion> findByQuestionIdInAndOrganizationIdOrderByVersionNumberDesc(
            Collection<UUID> questionIds, UUID organizationId);

    Optional<QuestionBankVersion> findFirstByQuestionIdAndStatusOrderByVersionNumberDesc(
            UUID questionId, QuestionVersionStatus status);

    boolean existsByOrganizationIdAndPromptHashAndStatus(
            UUID organizationId, String promptHash, QuestionVersionStatus status);

    Page<QuestionBankVersion> findByOrganizationIdAndSubjectIdAndStatusInOrderByCreatedAtDesc(
            UUID organizationId, UUID subjectId, Collection<QuestionVersionStatus> statuses, Pageable pageable);

    @Query("""
        select v from QuestionBankVersion v, QuestionBankQuestion q
        where v.organizationId = :organizationId
          and q.organizationId = :organizationId
          and q.id = v.questionId
          and v.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.SUBMITTED
          and (
              (v.requestedShareScope = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionShareScope.ORGANIZATION
               and :includeOrgSubmissions = true)
              or (v.requestedShareScope = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionShareScope.BRANCH
                  and ((:branchId is not null and v.requestedBranchId = :branchId)
                       or (:branchId is null and :allBranchSubmissions = true)))
          )
          and (:unrestricted = true or (:includeResourceIds = true and q.id in :resourceIds))
        order by v.createdAt asc, v.id asc
        """)
    Page<QuestionBankVersion> findReviewQueue(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("includeOrgSubmissions") boolean includeOrgSubmissions,
            @Param("allBranchSubmissions") boolean allBranchSubmissions,
            @Param("unrestricted") boolean unrestricted,
            @Param("includeResourceIds") boolean includeResourceIds,
            @Param("resourceIds") Collection<UUID> resourceIds,
            Pageable pageable);

    List<QuestionBankVersion> findByOrganizationIdAndSubjectIdAndClassIdAndQuestionTypeAndStatusInOrderByCreatedAtDesc(
            UUID organizationId, UUID subjectId, UUID classId, QuestionType questionType,
            Collection<QuestionVersionStatus> statuses, Pageable pageable);

    @Query("""
        select v from QuestionBankVersion v, QuestionBankQuestion q
        where v.organizationId = :organizationId
          and q.organizationId = :organizationId
          and q.id = v.questionId
          and q.archivedAt is null
          and v.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED
          and v.subjectId = :subjectId
          and (:classId is null or v.classId is null or v.classId = :classId)
          and (:questionType is null or v.questionType = :questionType)
          and (:difficulty is null or lower(v.difficulty) = :difficulty)
          and (:minimumMarks is null or v.maxMarks >= :minimumMarks)
          and (:maximumMarks is null or v.maxMarks <= :maximumMarks)
        order by v.createdAt desc, v.id
        """)
    Page<QuestionBankVersion> findApprovedCandidatesForPaper(
            @Param("organizationId") UUID organizationId,
            @Param("subjectId") UUID subjectId,
            @Param("classId") UUID classId,
            @Param("questionType") QuestionType questionType,
            @Param("difficulty") String difficulty,
            @Param("minimumMarks") java.math.BigDecimal minimumMarks,
            @Param("maximumMarks") java.math.BigDecimal maximumMarks,
            Pageable pageable);

    @Query("""
        select v from QuestionBankVersion v, QuestionBankQuestion q
        where v.organizationId = :organizationId
          and q.organizationId = :organizationId
          and q.id = v.questionId
          and q.archivedAt is null
          and v.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED
          and v.subjectId = :subjectId
          and (:classId is null or v.classId is null or v.classId = :classId)
          and (:questionType is null or v.questionType = :questionType)
          and (:difficulty is null or lower(v.difficulty) = :difficulty)
          and (:minimumMarks is null or v.maxMarks >= :minimumMarks)
          and (:maximumMarks is null or v.maxMarks <= :maximumMarks)
          and v.curriculumSchemeRevisionId = :curriculumRevisionId
          and (:curriculumWeekId is null or v.curriculumWeekId = :curriculumWeekId)
          and (:curriculumItemId is null or v.curriculumItemId = :curriculumItemId)
        order by v.createdAt desc, v.id
        """)
    Page<QuestionBankVersion> findApprovedCandidatesForPaperCurriculum(
            @Param("organizationId") UUID organizationId,
            @Param("subjectId") UUID subjectId,
            @Param("classId") UUID classId,
            @Param("questionType") QuestionType questionType,
            @Param("difficulty") String difficulty,
            @Param("minimumMarks") java.math.BigDecimal minimumMarks,
            @Param("maximumMarks") java.math.BigDecimal maximumMarks,
            @Param("curriculumRevisionId") UUID curriculumRevisionId,
            @Param("curriculumWeekId") UUID curriculumWeekId,
            @Param("curriculumItemId") UUID curriculumItemId,
            Pageable pageable);
}
