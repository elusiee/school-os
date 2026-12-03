package com.empuci.school_mgt_system.modules.grading.entity;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.dialect.type.PostgreSQLEnumJdbcType;
import org.hibernate.type.SqlTypes;
import org.hibernate.type.descriptor.jdbc.JsonJdbcType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "term_results")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TermResult {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "total_score", nullable = false, precision = 6, scale = 2)
    private BigDecimal totalScore;

    @Column(name = "average_score", nullable = false, precision = 5, scale = 2)
    private BigDecimal averageScore;

    private Integer position;

    @Column(precision = 4, scale = 2)
    private BigDecimal gpa;

    @Column(name = "teacher_remark")
    private String teacherRemark;

    @Column(name = "principal_remark")
    private String principalRemark;

    @Column(name = "grade_scale_id", insertable = false, updatable = false)
    private UUID gradeScaleId;

//    @Column(nullable = false)
//    private String status = "DRAFT"; // DRAFT, FINALIZED

    @Enumerated(EnumType.STRING)
    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(name = "status", nullable = false, columnDefinition = "result_status_enum")
    private TermResultStatus status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "coscholastic_metadata", columnDefinition = "jsonb")
    private Map<String, String> coscholasticMetadata; // e.g., {"Punctuality": "A", "Neatness": "Excellent"}

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "performance_metadata", columnDefinition = "jsonb")
    private Map<String, Object> performanceMetadata; // e.g., {"classAverage": 74.2, "classHighest": 92.5}

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "signatory_snapshot", columnDefinition = "jsonb")
    private Map<String, Object> signatorySnapshot;

    @Column(name = "teacher_signature_asset_id")
    private UUID teacherSignatureAssetId;

    @Column(name = "head_teacher_signature_asset_id")
    private UUID headTeacherSignatureAssetId;

    @Column(name = "school_stamp_asset_id")
    private UUID schoolStampAssetId;

    @Column(name = "generated_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant generatedAt = Instant.now();

    @Column(name = "template_version_id")
    private UUID templateVersionId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "template_snapshot", columnDefinition = "jsonb")
    private Map<String, Object> templateSnapshot;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_profile_id", nullable = false)
    private StudentProfile studentProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "term_id", nullable = false)
    private Term term;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_section_id", nullable = false)
    private ClassSection classSection;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grade_scale_id")
    private GradeScale gradeScale;
}
