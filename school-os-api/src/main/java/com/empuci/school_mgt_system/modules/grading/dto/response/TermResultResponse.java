package com.empuci.school_mgt_system.modules.grading.dto.response;

import com.empuci.school_mgt_system.modules.grading.entity.TermResultStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Whitelisted response projection for a term result.
 *
 * Student, term and class-section associations are flattened to {id, name}
 * style summaries, and the grade scale is represented by its id. This mirrors
 * the previous JSON shape without exposing the lazy JPA graph.
 */
public record TermResultResponse(
        UUID id,
        BigDecimal totalScore,
        BigDecimal averageScore,
        Integer position,
        BigDecimal gpa,
        String teacherRemark,
        String principalRemark,
        UUID gradeScaleId,
        GradeScaleRef gradeScale,
        TermResultStatus status,
        Map<String, String> coscholasticMetadata,
        Map<String, Object> performanceMetadata,
        Instant generatedAt,
        StudentRef studentProfile,
        Ref term,
        Ref classSection
) {
    public record StudentRef(UUID id, String admissionNumber) {}
    public record Ref(UUID id, String name) {}
    public record GradeScaleRef(UUID id, String name, String gradeLabel) {}
}
