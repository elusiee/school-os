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
@Table(name = "assessment_paper_snapshots")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentPaperSnapshot {

    @Id
    @UuidGenerator
    @GeneratedValue
    private UUID id;

    @Column(name = "version_id", nullable = false, updatable = false, unique = true)
    private UUID versionId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "paper_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String paperJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "answer_key_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String answerKeyJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "print_paper_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String printPaperJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "print_answer_key_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String printAnswerKeyJson;

    @Column(name = "snapshot_sha256", nullable = false, updatable = false, length = 64)
    private String snapshotSha256;

    @Column(name = "published_by", updatable = false)
    private UUID publishedBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
