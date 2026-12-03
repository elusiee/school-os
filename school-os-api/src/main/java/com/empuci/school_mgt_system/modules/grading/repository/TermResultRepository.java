package com.empuci.school_mgt_system.modules.grading.repository;

import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.entity.TermResultStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TermResultRepository extends JpaRepository<TermResult, UUID> {
    Optional<TermResult> findByStudentProfileIdAndTermId(UUID studentProfileId, UUID termId);
    List<TermResult> findByClassSectionIdAndTermIdOrderByAverageScoreDesc(UUID classSectionId, UUID termId);

    List<TermResult> findByClassSectionIdAndTermIdAndStatus(UUID classSectionId, UUID id, TermResultStatus termResultStatus);

    List<TermResult> findByTermIdAndStatus(UUID termId, TermResultStatus status);

    @Query("SELECT r FROM TermResult r WHERE r.classSection.branch.id = ?#{T(com.empuci.school_mgt_system.security.BranchContext).getBranchId()} " +
            "AND r.studentProfile.id = :studentId AND r.term.id = :termId")
    Optional<TermResult> findByStudentAndTermSecurely(UUID studentId, UUID termId);

    @Query("""
    SELECT tr
    FROM TermResult tr
    WHERE tr.studentProfile.id IN :studentIds
      AND tr.term.id = :termId
""")
    List<TermResult> findByStudentProfileIdInAndTermId(
            @Param("studentIds") Collection<UUID> studentIds,
            @Param("termId") UUID termId
    );

    /** Latest published result per child. Parents must never see a draft position. */
    @Query("""
    SELECT tr
    FROM TermResult tr
    WHERE tr.studentProfile.id IN :studentIds
      AND tr.studentProfile.organization.id = :organizationId
      AND tr.status = :status
    ORDER BY tr.generatedAt DESC, tr.id DESC
    """)
    List<TermResult> findPublishedForStudents(
            @Param("studentIds") Collection<UUID> studentIds,
            @Param("organizationId") UUID organizationId,
            @Param("status") TermResultStatus status
    );
}
