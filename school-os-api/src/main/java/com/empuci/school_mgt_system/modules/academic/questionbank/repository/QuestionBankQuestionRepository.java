package com.empuci.school_mgt_system.modules.academic.questionbank.repository;

import com.empuci.school_mgt_system.modules.academic.questionbank.entity.QuestionBankQuestion;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuestionBankQuestionRepository extends JpaRepository<QuestionBankQuestion, UUID> {

    Optional<QuestionBankQuestion> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<QuestionBankQuestion> findByIdInAndOrganizationId(Collection<UUID> ids, UUID organizationId);

    Page<QuestionBankQuestion> findByOrganizationIdAndArchivedAtIsNullOrderByUpdatedAtDesc(
            UUID organizationId, Pageable pageable);

    @Query("""
        select q from QuestionBankQuestion q
        where q.organizationId = :organizationId
          and q.archivedAt is null
          and (
              q.ownerUserId = :userId
              or q.shareScope = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionShareScope.ORGANIZATION
              or (q.shareScope = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionShareScope.BRANCH
                  and ((:branchId is not null and q.branchId = :branchId)
                       or (:branchId is null and :allBranchShares = true)))
              or (:includeResourceIds = true and q.id in :resourceIds)
          )
          and (:subjectId is null or exists (
              select v.id from QuestionBankVersion v
              where v.questionId = q.id and v.subjectId = :subjectId
                and (
                    (v.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED
                     and v.versionNumber = (select max(v2.versionNumber) from QuestionBankVersion v2
                                            where v2.questionId = q.id
                                              and v2.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED))
                    or (q.ownerUserId = :userId and v.versionNumber =
                        (select max(v3.versionNumber) from QuestionBankVersion v3 where v3.questionId = q.id))
                )
          ))
          and (:classId is null or exists (
              select v.id from QuestionBankVersion v
              where v.questionId = q.id and v.classId = :classId
                and (
                    (v.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED
                     and v.versionNumber = (select max(v2.versionNumber) from QuestionBankVersion v2
                                            where v2.questionId = q.id
                                              and v2.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED))
                    or (q.ownerUserId = :userId and v.versionNumber =
                        (select max(v3.versionNumber) from QuestionBankVersion v3 where v3.questionId = q.id))
                )
          ))
          and (:questionType is null or exists (
              select v.id from QuestionBankVersion v
              where v.questionId = q.id and v.questionType = :questionType
                and (
                    (v.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED
                     and v.versionNumber = (select max(v2.versionNumber) from QuestionBankVersion v2
                                            where v2.questionId = q.id
                                              and v2.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED))
                    or (q.ownerUserId = :userId and v.versionNumber =
                        (select max(v3.versionNumber) from QuestionBankVersion v3 where v3.questionId = q.id))
                )
          ))
          and (:difficulty is null or exists (
              select v.id from QuestionBankVersion v
              where v.questionId = q.id and lower(v.difficulty) = :difficulty
                and (
                    (v.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED
                     and v.versionNumber = (select max(v2.versionNumber) from QuestionBankVersion v2
                                            where v2.questionId = q.id
                                              and v2.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED))
                    or (q.ownerUserId = :userId and v.versionNumber =
                        (select max(v3.versionNumber) from QuestionBankVersion v3 where v3.questionId = q.id))
                )
          ))
          and (:topicId is null or exists (
              select v.id from QuestionBankVersion v
              join QuestionBankVersionTopic vt on vt.versionId = v.id
              where v.questionId = q.id and vt.organizationId = :organizationId and vt.topicId = :topicId
                and (
                    (v.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED
                     and v.versionNumber = (select max(v2.versionNumber) from QuestionBankVersion v2
                                            where v2.questionId = q.id
                                              and v2.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED))
                    or (q.ownerUserId = :userId and v.versionNumber =
                        (select max(v3.versionNumber) from QuestionBankVersion v3 where v3.questionId = q.id))
                )
          ))
          and (:hasCurriculumFilters = false or exists (
              select v.id from QuestionBankVersion v
              where v.questionId = q.id
                and (:subjectId is null or v.subjectId = :subjectId)
                and (:classId is null or v.classId = :classId)
                and (:academicSessionId is null or v.academicSessionId = :academicSessionId)
                and (:termId is null or v.termId = :termId)
                and (:curriculumRevisionId is null or v.curriculumSchemeRevisionId = :curriculumRevisionId)
                and (:curriculumWeekId is null or v.curriculumWeekId = :curriculumWeekId)
                and (:curriculumItemId is null or v.curriculumItemId = :curriculumItemId)
                and (
                    (v.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED
                     and v.versionNumber = (select max(v2.versionNumber) from QuestionBankVersion v2
                                            where v2.questionId = q.id
                                              and v2.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED))
                    or (q.ownerUserId = :userId and v.versionNumber =
                        (select max(v3.versionNumber) from QuestionBankVersion v3 where v3.questionId = q.id))
                )
          ))
          and (:searchDisabled = true or exists (
              select v.id from QuestionBankVersion v
              where v.questionId = q.id
                and (lower(v.promptText) like :searchPattern
                     or lower(v.tagsText) like :searchPattern)
                and (
                    (v.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED
                     and v.versionNumber = (select max(v2.versionNumber) from QuestionBankVersion v2
                                            where v2.questionId = q.id
                                              and v2.status = com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus.APPROVED))
                    or (q.ownerUserId = :userId and v.versionNumber =
                        (select max(v3.versionNumber) from QuestionBankVersion v3 where v3.questionId = q.id))
                )
          ))
        order by q.updatedAt desc, q.id desc
        """)
    Page<QuestionBankQuestion> searchVisible(
            @Param("organizationId") UUID organizationId,
            @Param("userId") UUID userId,
            @Param("branchId") UUID branchId,
            @Param("allBranchShares") boolean allBranchShares,
            @Param("includeResourceIds") boolean includeResourceIds,
            @Param("resourceIds") java.util.Collection<UUID> resourceIds,
            @Param("subjectId") UUID subjectId,
            @Param("classId") UUID classId,
            @Param("questionType") com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType questionType,
            @Param("difficulty") String difficulty,
            @Param("topicId") UUID topicId,
            @Param("academicSessionId") UUID academicSessionId,
            @Param("termId") UUID termId,
            @Param("curriculumRevisionId") UUID curriculumRevisionId,
            @Param("curriculumWeekId") UUID curriculumWeekId,
            @Param("curriculumItemId") UUID curriculumItemId,
            @Param("hasCurriculumFilters") boolean hasCurriculumFilters,
            @Param("searchDisabled") boolean searchDisabled,
            @Param("searchPattern") String searchPattern,
            Pageable pageable);
}
