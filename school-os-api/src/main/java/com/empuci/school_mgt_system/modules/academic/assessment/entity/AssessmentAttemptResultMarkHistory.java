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
@Table(name = "assessment_attempt_result_mark_history")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentAttemptResultMarkHistory {
    @Id
    @UuidGenerator
    private UUID id;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "branch_id", nullable = false)
    private UUID branchId;
    @Column(name = "mark_id", nullable = false)
    private UUID markId;
    @Column(name = "result_id", nullable = false)
    private UUID resultId;
    @Column(name = "attempt_id", nullable = false)
    private UUID attemptId;
    @Column(name = "question_number", nullable = false)
    private int questionNumber;
    @Enumerated(EnumType.STRING)
    @Column(name = "previous_marking_status", length = 24)
    private AssessmentAttemptMarkingStatus previousMarkingStatus;
    @Column(name = "previous_awarded_marks", precision = 10, scale = 2)
    private BigDecimal previousAwardedMarks;
    @Column(name = "previous_reviewer_id")
    private UUID previousReviewerId;
    @Column(name = "previous_reviewed_at")
    private OffsetDateTime previousReviewedAt;
    @Column(name = "previous_review_reason", columnDefinition = "text")
    private String previousReviewReason;
    @Enumerated(EnumType.STRING)
    @Column(name = "new_marking_status", nullable = false, length = 24)
    private AssessmentAttemptMarkingStatus newMarkingStatus;
    @Column(name = "new_awarded_marks", precision = 10, scale = 2)
    private BigDecimal newAwardedMarks;
    @Column(name = "new_reviewer_id", nullable = false)
    private UUID newReviewerId;
    @Column(name = "new_reviewed_at", nullable = false)
    private OffsetDateTime newReviewedAt;
    @Column(name = "new_review_reason", columnDefinition = "text")
    private String newReviewReason;
    @CreationTimestamp
    @Column(name = "created_at", updatable = false, nullable = false)
    private OffsetDateTime createdAt;
}
