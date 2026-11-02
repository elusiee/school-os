package com.empuci.school_mgt_system.modules.grading.repository;

import com.empuci.school_mgt_system.modules.grading.entity.GradeScale;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GradeScaleRepository extends JpaRepository<GradeScale, UUID> {
//    List<GradeScale> findByOrganizationId(UUID organizationId);

    @Query("SELECT g FROM GradeScale g WHERE g.organization.id = :orgId AND :score BETWEEN g.minScore AND g.maxScore")
    Optional<GradeScale> findMatchingGrade(@Param("orgId") UUID orgId, @Param("score") BigDecimal score);

    @Query("""
    SELECT gs
    FROM GradeScale gs
    WHERE gs.organization.id = :organizationId
    ORDER BY gs.minScore ASC
""")
    List<GradeScale> findByOrganizationId(
            @Param("organizationId") UUID organizationId
    );

    List<GradeScale> findAllByOrganization_IdOrderByMinScoreDesc(
            UUID organizationId
    );

    Optional<GradeScale> findByIdAndOrganization_Id(
            UUID id,
            UUID organizationId
    );

    boolean existsByOrganization_IdAndMinScoreLessThanEqualAndMaxScoreGreaterThanEqualAndIdNot(
            UUID organizationId,
            BigDecimal newMaxScore,
            BigDecimal newMinScore,
            UUID excludedId
    );

    boolean existsByOrganization_IdAndMinScoreLessThanEqualAndMaxScoreGreaterThanEqual(
            UUID organizationId,
            BigDecimal maxScore,
            BigDecimal minScore
    );

}