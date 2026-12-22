package com.empuci.school_mgt_system.modules.grading.entity;

import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "student_scores")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class StudentScore {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "score_earned", nullable = false)
    private BigDecimal scoreEarned;

    @Column(name = "recorded_by", nullable = false)
    private UUID recordedBy;

    @Column(name = "recorded_at", nullable = false)
    @Builder.Default
    private Instant recordedAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();

    @Column(name = "submitted", nullable = false)
    @Builder.Default
    private Boolean submitted = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_profile_id", nullable = false)
    private StudentProfile studentProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assessment_config_id", nullable = false)
    private AssessmentConfig assessmentConfig;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_section_id", nullable = false)
    private ClassSection classSection;

    @Column(name = "cbt_attempt_id")
    private UUID cbtAttemptId;

    @Column(name = "cbt_result_id")
    private UUID cbtResultId;

    @Column(name = "cbt_transfer_key", length = 64)
    private String cbtTransferKey;
}
