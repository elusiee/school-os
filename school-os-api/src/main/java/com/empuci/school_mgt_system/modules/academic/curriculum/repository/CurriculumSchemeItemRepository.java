package com.empuci.school_mgt_system.modules.academic.curriculum.repository;

import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface CurriculumSchemeItemRepository extends JpaRepository<CurriculumSchemeItem, UUID> {

    java.util.Optional<CurriculumSchemeItem> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<CurriculumSchemeItem> findByOrganizationIdAndRevisionIdInOrderByRevisionIdAscWeekIdAscItemOrderAsc(
            UUID organizationId, List<UUID> revisionIds);

    @Query("""
            select i from CurriculumSchemeItem i
            where i.organizationId = :organizationId and i.revisionId = :revisionId
            order by i.weekId, i.parentItemId, i.itemOrder, i.title
            """)
    List<CurriculumSchemeItem> findAllInRevision(
            @Param("organizationId") UUID organizationId,
            @Param("revisionId") UUID revisionId);

    void deleteByOrganizationIdAndRevisionId(UUID organizationId, UUID revisionId);
}
