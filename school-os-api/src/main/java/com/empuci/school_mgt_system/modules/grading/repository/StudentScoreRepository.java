package com.empuci.school_mgt_system.modules.grading.repository;

import com.empuci.school_mgt_system.modules.grading.entity.StudentScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudentScoreRepository extends JpaRepository<StudentScore, UUID> {
    // Fetches a specific student score based student profile ID and branch_id in assessment_config and assessment configuration ID
    Optional<StudentScore> findByStudentProfileIdAndAssessmentConfigId(UUID studentProfileId, UUID assessmentConfigId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select s from StudentScore s
        where s.studentProfile.id = :studentProfileId
          and s.assessmentConfig.id = :assessmentConfigId
        """)
    Optional<StudentScore> findForTransferUpdate(
            @Param("studentProfileId") UUID studentProfileId,
            @Param("assessmentConfigId") UUID assessmentConfigId);

    Optional<StudentScore> findByCbtTransferKey(String cbtTransferKey);

    Optional<StudentScore> findByIdAndStudentProfileBranchId(UUID id, UUID branchId);

    // Fetches all individual component test scores for a student during a specific term
    List<StudentScore> findByStudentProfileIdAndClassSectionId(UUID studentProfileId, UUID classSectionId);

    List<StudentScore> findByStudentProfileIdInAndClassSectionId(List<UUID> studentIds, UUID classSectionId);

    List<StudentScore> findByClassSectionIdAndAssessmentConfigId(UUID classSectionId, UUID configId);

    // Inside com.empuci.school_mgt_system.modules.grading.repository.StudentScoreRepository

    @Query("SELECT ss FROM StudentScore ss " +
            "INNER JOIN ss.assessmentConfig ac " +
            "WHERE ss.studentProfile.id = :studentProfileId " +
            "AND ac.academicSession.id = :sessionId " +
            "AND ac.term.id = :termId")
    List<StudentScore> findAllStudentScoresForTerm(
            @Param("studentProfileId") UUID studentProfileId,
            @Param("sessionId") UUID sessionId,
            @Param("termId") UUID termId
    );

}