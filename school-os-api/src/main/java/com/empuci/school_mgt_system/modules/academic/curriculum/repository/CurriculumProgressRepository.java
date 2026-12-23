package com.empuci.school_mgt_system.modules.academic.curriculum.repository;

import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgress;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CurriculumProgressRepository extends JpaRepository<CurriculumProgress, UUID> {

    @Modifying
    @Query(value = """
            INSERT INTO curriculum_progress
                (id, organization_id, revision_id, academic_session_id, term_id, class_id,
                 subject_id, section_id, item_id, status, version)
            VALUES
                (gen_random_uuid(), :organizationId, :revisionId, :sessionId, :termId, :classId,
                 :subjectId, :sectionId, :itemId, 'NOT_STARTED', 0)
            ON CONFLICT (organization_id, section_id, item_id) DO NOTHING
            """, nativeQuery = true)
    int insertNotStartedIfMissing(
            @Param("organizationId") UUID organizationId,
            @Param("revisionId") UUID revisionId,
            @Param("sessionId") UUID sessionId,
            @Param("termId") UUID termId,
            @Param("classId") UUID classId,
            @Param("subjectId") UUID subjectId,
            @Param("sectionId") UUID sectionId,
            @Param("itemId") UUID itemId);

    @Modifying
    @Query(value = """
            INSERT INTO curriculum_progress
                (id, organization_id, revision_id, academic_session_id, term_id, class_id,
                 subject_id, section_id, item_id, status, version)
            SELECT gen_random_uuid(), r.organization_id, r.id, r.academic_session_id, r.term_id,
                   r.class_id, r.subject_id, :sectionId, i.id, 'NOT_STARTED', 0
            FROM curriculum_scheme_revisions r
            JOIN curriculum_scheme_items i
              ON i.organization_id = r.organization_id AND i.revision_id = r.id
            WHERE r.organization_id = :organizationId
              AND r.id = :revisionId
              AND r.status = 'PUBLISHED'
            ON CONFLICT (organization_id, section_id, item_id) DO NOTHING
            """, nativeQuery = true)
    int initializePublishedRevisionForSection(
            @Param("organizationId") UUID organizationId,
            @Param("revisionId") UUID revisionId,
            @Param("sectionId") UUID sectionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select p from CurriculumProgress p
            where p.organizationId = :organizationId
              and p.sectionId = :sectionId and p.itemId = :itemId
            """)
    Optional<CurriculumProgress> lockCurrent(
            @Param("organizationId") UUID organizationId,
            @Param("sectionId") UUID sectionId,
            @Param("itemId") UUID itemId);

    List<CurriculumProgress> findByOrganizationIdAndSectionIdAndRevisionId(
            UUID organizationId, UUID sectionId, UUID revisionId);

    List<CurriculumProgress> findByOrganizationIdAndSectionIdAndRevisionIdIn(
            UUID organizationId, UUID sectionId, List<UUID> revisionIds);

    List<CurriculumProgress> findByOrganizationIdAndSectionIdInAndRevisionId(
            UUID organizationId, List<UUID> sectionIds, UUID revisionId);
}
