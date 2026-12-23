package com.empuci.school_mgt_system.modules.academic.curriculum.repository;

import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeRevision;
import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumSchemeStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CurriculumSchemeRevisionRepository extends JpaRepository<CurriculumSchemeRevision, UUID> {

    Optional<CurriculumSchemeRevision> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<CurriculumSchemeRevision> findByOrganizationIdAndSchemeIdInAndStatus(
            UUID organizationId, List<UUID> schemeIds, CurriculumSchemeStatus status);

    List<CurriculumSchemeRevision> findByOrganizationIdAndSchemeIdOrderByRevisionNumberDesc(
            UUID organizationId, UUID schemeId);

    Optional<CurriculumSchemeRevision> findFirstByOrganizationIdAndSchemeIdAndStatusOrderByRevisionNumberDesc(
            UUID organizationId, UUID schemeId, CurriculumSchemeStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select r from CurriculumSchemeRevision r
            where r.organizationId = :organizationId and r.schemeId = :schemeId
              and r.status = :status
            """)
    Optional<CurriculumSchemeRevision> lockBySchemeAndStatus(
            @Param("organizationId") UUID organizationId,
            @Param("schemeId") UUID schemeId,
            @Param("status") CurriculumSchemeStatus status);
}
