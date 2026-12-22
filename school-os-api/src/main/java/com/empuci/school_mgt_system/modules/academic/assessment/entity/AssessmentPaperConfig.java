package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "assessment_paper_configs")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentPaperConfig {

    @Id
    @Column(name = "version_id")
    private UUID versionId;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "template_id")
    private UUID templateId;

    @Enumerated(EnumType.STRING)
    @Column(name = "build_mode", nullable = false, length = 20)
    private AssessmentPaperBuildMode buildMode;

    @Column(nullable = false, columnDefinition = "text")
    private String instructions;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts = 1;

    @Enumerated(EnumType.STRING)
    @Column(name = "navigation_mode", nullable = false, length = 20)
    private AssessmentNavigationMode navigationMode = AssessmentNavigationMode.FREE;

    @Column(name = "total_marks", nullable = false, precision = 10, scale = 2)
    private BigDecimal totalMarks;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
