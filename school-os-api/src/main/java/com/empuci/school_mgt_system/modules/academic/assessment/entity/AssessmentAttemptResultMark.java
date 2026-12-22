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
@Table(name = "assessment_attempt_result_marks")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentAttemptResultMark {
    @Id
    @UuidGenerator
    private UUID id;
    @Column(name = "result_id", nullable = false)
    private UUID resultId;
    @Column(name = "question_number", nullable = false)
    private int questionNumber;
    @Column(name = "question_version_id", nullable = false)
    private UUID questionVersionId;
    @Enumerated(EnumType.STRING)
    @Column(name = "marking_status", nullable = false, length = 24)
    private AssessmentAttemptMarkingStatus markingStatus;
    @Column(name = "awarded_marks", precision = 10, scale = 2)
    private BigDecimal awardedMarks;
    @Column(name = "maximum_marks", nullable = false, precision = 10, scale = 2)
    private BigDecimal maximumMarks;
    @Column(name = "reviewer_id")
    private UUID reviewerId;
    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;
    @Column(name = "review_reason", columnDefinition = "text")
    private String reviewReason;
    @CreationTimestamp
    @Column(name = "created_at", updatable = false, nullable = false)
    private OffsetDateTime createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
