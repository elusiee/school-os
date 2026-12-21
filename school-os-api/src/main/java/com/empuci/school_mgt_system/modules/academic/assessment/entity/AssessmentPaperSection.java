package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

@Entity
@Table(name = "assessment_paper_sections")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentPaperSection {

    @Id
    @UuidGenerator
    @GeneratedValue
    private UUID id;

    @Column(name = "version_id", nullable = false)
    private UUID versionId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "class_id")
    private UUID classId;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String instructions;

    @Column(name = "time_guidance_minutes")
    private Integer timeGuidanceMinutes;

    @Column(name = "section_order", nullable = false)
    private int sectionOrder;

    @Column(name = "required_answer_count")
    private Integer requiredAnswerCount;
}
