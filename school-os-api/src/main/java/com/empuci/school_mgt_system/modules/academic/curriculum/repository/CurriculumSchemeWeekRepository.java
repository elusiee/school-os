package com.empuci.school_mgt_system.modules.academic.curriculum.repository;

import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeWeek;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CurriculumSchemeWeekRepository extends JpaRepository<CurriculumSchemeWeek, UUID> {
    List<CurriculumSchemeWeek> findByOrganizationIdAndRevisionIdOrderByWeekOrder(UUID organizationId, UUID revisionId);
    List<CurriculumSchemeWeek> findByOrganizationIdAndRevisionIdInOrderByRevisionIdAscWeekOrder(
            UUID organizationId, List<UUID> revisionIds);
    void deleteByOrganizationIdAndRevisionId(UUID organizationId, UUID revisionId);
}
