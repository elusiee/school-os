package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "assessment_cbt_score_reconciliations")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentCbtScoreReconciliation {
    @Id
    @UuidGenerator
    private UUID id;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "branch_id", nullable = false)
    private UUID branchId;
    @Column(name = "attempt_id", nullable = false)
    private UUID attemptId;
    @Column(name = "result_id", nullable = false)
    private UUID resultId;
    @Column(name = "student_score_id", nullable = false)
    private UUID studentScoreId;
    @Column(name = "assessment_config_id", nullable = false)
    private UUID assessmentConfigId;
    @Column(name = "class_section_id", nullable = false)
    private UUID classSectionId;
    @Column(name = "previous_score", nullable = false, precision = 10, scale = 2)
    private BigDecimal previousScore;
    @Column(name = "reconciled_score", nullable = false, precision = 10, scale = 2)
    private BigDecimal reconciledScore;
    @Column(name = "maximum_score", nullable = false, precision = 10, scale = 2)
    private BigDecimal maximumScore;
    @Column(nullable = false, columnDefinition = "text")
    private String reason;
    @Column(name = "reconciled_by", nullable = false)
    private UUID reconciledBy;
    @CreationTimestamp
    @Column(name = "reconciled_at", updatable = false, nullable = false)
    private OffsetDateTime reconciledAt;
}
