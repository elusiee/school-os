package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "assessment_attempt_answers")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentAttemptAnswer {
    @Id
    @UuidGenerator
    private UUID id;
    @Column(name = "attempt_id", nullable = false)
    private UUID attemptId;
    @Column(name = "question_number", nullable = false)
    private int questionNumber;
    @Column(name = "question_version_id", nullable = false)
    private UUID questionVersionId;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "answer_json", nullable = false, columnDefinition = "jsonb")
    private String answerJson;
    @Column(name = "sync_version", nullable = false)
    private long syncVersion = 1;
    @Column(name = "client_updated_at")
    private OffsetDateTime clientUpdatedAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
