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
@Table(name = "assessment_cbt_score_transfers")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentCbtScoreTransfer {
    @Id
    @UuidGenerator
    private UUID id;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "branch_id", nullable = false)
    private UUID branchId;
    @Column(name = "attempt_id", nullable = false)
    private UUID attemptId;
    @Column(name = "result_id", nullable = false, unique = true)
    private UUID resultId;
    @Column(name = "student_score_id", nullable = false, unique = true)
    private UUID studentScoreId;
    @Column(name = "assessment_config_id", nullable = false)
    private UUID assessmentConfigId;
    @Column(name = "class_section_id", nullable = false)
    private UUID classSectionId;
    @Column(name = "transfer_key", nullable = false, unique = true, length = 64)
    private String transferKey;
    @Column(name = "transferred_marks", nullable = false, precision = 10, scale = 2)
    private BigDecimal transferredMarks;
    @Column(name = "transferred_maximum", nullable = false, precision = 10, scale = 2)
    private BigDecimal transferredMaximum;
    @Column(name = "transferred_by", nullable = false)
    private UUID transferredBy;
    @CreationTimestamp
    @Column(name = "transferred_at", nullable = false, updatable = false)
    private OffsetDateTime transferredAt;
}
