package com.empuci.school_mgt_system.modules.academic.questionbank.repository;

import com.empuci.school_mgt_system.modules.academic.questionbank.entity.QuestionBankTopic;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionBankTopicRepository extends JpaRepository<QuestionBankTopic, UUID> {

    Optional<QuestionBankTopic> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<QuestionBankTopic> findByIdAndOrganizationIdAndArchivedAtIsNull(UUID id, UUID organizationId);

    List<QuestionBankTopic> findByOrganizationIdAndArchivedAtIsNullOrderByNameAsc(UUID organizationId);

    List<QuestionBankTopic> findByOrganizationIdOrderByNameAsc(UUID organizationId);

    @Query("""
        select count(t) > 0 from QuestionBankVersionTopic vt, QuestionBankTopic t
        where vt.organizationId = :organizationId and vt.topicId = t.id
          and t.id = :topicId
        """)
    boolean isUsedByVersion(@Param("organizationId") UUID organizationId, @Param("topicId") UUID topicId);
}
