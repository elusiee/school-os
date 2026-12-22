package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "assessment_attempt_results")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentAttemptResult {
    @Id
    @UuidGenerator
    private UUID id;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "branch_id", nullable = false)
    private UUID branchId;
    @Column(name = "attempt_id", nullable = false, unique = true)
    private UUID attemptId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private AssessmentAttemptResultStatus status;
    @Column(name = "total_awarded", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalAwarded;
    @Column(name = "total_maximum", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalMaximum;
    @Column(name = "approved_by")
    private UUID approvedBy;
    @Column(name = "approved_at")
    private OffsetDateTime approvedAt;
    @Column(name = "published_at")
    private OffsetDateTime publishedAt;
    @Column(name = "correction_reason", columnDefinition = "text")
    private String correctionReason;
    @Column(name = "corrected_by")
    private UUID correctedBy;
    @Column(name = "corrected_at")
    private OffsetDateTime correctedAt;
    @CreationTimestamp
    @Column(name = "created_at", updatable = false, nullable = false)
    private OffsetDateTime createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
