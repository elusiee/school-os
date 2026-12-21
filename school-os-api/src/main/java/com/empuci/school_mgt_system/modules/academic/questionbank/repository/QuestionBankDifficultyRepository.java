package com.empuci.school_mgt_system.modules.academic.questionbank.repository;

import com.empuci.school_mgt_system.modules.academic.questionbank.entity.QuestionBankDifficulty;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuestionBankDifficultyRepository extends JpaRepository<QuestionBankDifficulty, UUID> {

    Optional<QuestionBankDifficulty> findByIdAndOrganizationIdAndArchivedAtIsNull(UUID id, UUID organizationId);

    List<QuestionBankDifficulty> findByOrganizationIdAndArchivedAtIsNullOrderByLabelAsc(UUID organizationId);

    boolean existsByOrganizationIdAndLabelIgnoreCaseAndArchivedAtIsNull(UUID organizationId, String label);
}
