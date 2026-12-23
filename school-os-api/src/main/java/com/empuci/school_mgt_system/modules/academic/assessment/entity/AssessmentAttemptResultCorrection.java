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
@Table(name = "assessment_attempt_result_corrections")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentAttemptResultCorrection {
    @Id
    @UuidGenerator
    private UUID id;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "branch_id", nullable = false)
    private UUID branchId;
    @Column(name = "result_id", nullable = false)
    private UUID resultId;
    @Column(name = "attempt_id", nullable = false)
    private UUID attemptId;
    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", nullable = false, length = 24)
    private AssessmentAttemptResultStatus previousStatus;
    @Enumerated(EnumType.STRING)
    @Column(name = "corrected_status", nullable = false, length = 24)
    private AssessmentAttemptResultStatus correctedStatus;
    @Column(name = "previous_total_awarded", nullable = false, precision = 10, scale = 2)
    private BigDecimal previousTotalAwarded;
    @Column(name = "corrected_total_awarded", nullable = false, precision = 10, scale = 2)
    private BigDecimal correctedTotalAwarded;
    @Column(name = "total_maximum", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalMaximum;
    @Column(nullable = false, columnDefinition = "text")
    private String reason;
    @Column(name = "corrected_by", nullable = false)
    private UUID correctedBy;
    @CreationTimestamp
    @Column(name = "corrected_at", updatable = false, nullable = false)
    private OffsetDateTime correctedAt;
}
