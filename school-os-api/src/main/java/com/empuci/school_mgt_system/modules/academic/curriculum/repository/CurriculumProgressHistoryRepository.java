package com.empuci.school_mgt_system.modules.academic.curriculum.repository;

import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgressHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CurriculumProgressHistoryRepository extends JpaRepository<CurriculumProgressHistory, UUID> {
    List<CurriculumProgressHistory> findByOrganizationIdAndSectionIdAndItemIdOrderByCreatedAtDesc(
            UUID organizationId, UUID sectionId, UUID itemId);
}
