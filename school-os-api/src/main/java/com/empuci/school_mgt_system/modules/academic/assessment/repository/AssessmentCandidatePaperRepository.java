package com.empuci.school_mgt_system.modules.academic.assessment.repository;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidatePaper;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AssessmentCandidatePaperRepository extends JpaRepository<AssessmentCandidatePaper, UUID> {
    Optional<AssessmentCandidatePaper> findByCandidateId(UUID candidateId);
    @Query(value = """
            SELECT cp.*
            FROM assessment_candidate_papers cp
            JOIN assessment_paper_snapshots ps ON ps.id = cp.snapshot_id
            WHERE cp.candidate_id = :candidateId
              AND ps.version_id = :versionId
            """, nativeQuery = true)
    Optional<AssessmentCandidatePaper> findByCandidateIdAndSnapshotVersionId(
            @Param("candidateId") UUID candidateId,
            @Param("versionId") UUID versionId);

    @Query(value = """
            SELECT cp.*
            FROM assessment_candidate_papers cp
            JOIN assessment_paper_snapshots ps ON ps.id = cp.snapshot_id
            WHERE cp.id = :paperId
              AND cp.candidate_id = :candidateId
              AND ps.version_id = :versionId
            """, nativeQuery = true)
    Optional<AssessmentCandidatePaper> findByIdAndCandidateIdAndSnapshotVersionId(
            @Param("paperId") UUID paperId,
            @Param("candidateId") UUID candidateId,
            @Param("versionId") UUID versionId);

    long countBySnapshotId(UUID snapshotId);
}
