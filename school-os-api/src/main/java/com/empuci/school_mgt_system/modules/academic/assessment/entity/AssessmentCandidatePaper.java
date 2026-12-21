package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "assessment_candidate_papers")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentCandidatePaper {

    @Id
    @UuidGenerator
    @GeneratedValue
    private UUID id;

    @Column(name = "snapshot_id", nullable = false, updatable = false)
    private UUID snapshotId;

    @Column(name = "candidate_id", nullable = false, updatable = false, unique = true)
    private UUID candidateId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "paper_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String paperJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "answer_key_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String answerKeyJson;

    @Column(name = "variant_sha256", nullable = false, updatable = false, length = 64)
    private String variantSha256;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
