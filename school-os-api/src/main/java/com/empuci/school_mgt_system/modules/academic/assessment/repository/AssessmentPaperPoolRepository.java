package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentPaperPool;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AssessmentPaperPoolRepository extends JpaRepository<AssessmentPaperPool, UUID> {
    List<AssessmentPaperPool> findBySectionIdOrderByPoolOrder(UUID sectionId);
    List<AssessmentPaperPool> findBySectionIdInOrderBySectionIdAscPoolOrderAsc(List<UUID> sectionIds);
    void deleteBySectionIdIn(List<UUID> sectionIds);
}
