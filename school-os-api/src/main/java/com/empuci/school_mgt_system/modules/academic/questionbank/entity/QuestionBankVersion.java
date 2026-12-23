package com.empuci.school_mgt_system.modules.academic.questionbank.entity;

import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionShareScope;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionVersionStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "question_bank_versions")
@Getter
@Setter
@NoArgsConstructor
public class QuestionBankVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "question_id", nullable = false, updatable = false)
    private UUID questionId;

    @Column(name = "version_number", nullable = false, updatable = false)
    private int versionNumber;

    @Column(name = "previous_version_id", updatable = false)
    private UUID previousVersionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", nullable = false, updatable = false, length = 30)
    private QuestionType questionType;

    @Column(name = "subject_id", nullable = false, updatable = false)
    private UUID subjectId;

    @Column(name = "class_id", updatable = false)
    private UUID classId;

    @Column(name = "academic_session_id", updatable = false)
    private UUID academicSessionId;

    @Column(name = "term_id", updatable = false)
    private UUID termId;

    @Column(name = "curriculum_scheme_revision_id", updatable = false)
    private UUID curriculumSchemeRevisionId;

    @Column(name = "curriculum_week_id", updatable = false)
    private UUID curriculumWeekId;

    @Column(name = "curriculum_item_id", updatable = false)
    private UUID curriculumItemId;

    @Column(name = "max_marks", nullable = false, updatable = false, precision = 8, scale = 2)
    private BigDecimal maxMarks;

    @Column(name = "difficulty", updatable = false, length = 80)
    private String difficulty;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "prompt_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String promptJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "options_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String optionsJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "answer_key_json", updatable = false, columnDefinition = "jsonb")
    private String answerKeyJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "marking_rules_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String markingRulesJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String tagsJson;

    @Column(name = "tags_text", nullable = false, updatable = false, columnDefinition = "text")
    private String tagsText;

    @Column(name = "prompt_text", nullable = false, updatable = false, columnDefinition = "text")
    private String promptText;

    @Column(name = "prompt_hash", nullable = false, updatable = false, length = 64)
    private String promptHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuestionVersionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "requested_share_scope", nullable = false, length = 20)
    private QuestionShareScope requestedShareScope = QuestionShareScope.PRIVATE;

    @Column(name = "requested_branch_id")
    private UUID requestedBranchId;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "submitted_by")
    private UUID submittedBy;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "review_note", length = 2000)
    private String reviewNote;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
