package com.empuci.school_mgt_system.modules.grading.dto.response;

import com.empuci.school_mgt_system.modules.grading.entity.GradeScale;

import java.math.BigDecimal;
import java.util.UUID;

public record GradeScaleResponse(
        UUID id,
        String name,
        BigDecimal minScore,
        BigDecimal maxScore,
        String gradeLabel,
        String remark
) {
    public static GradeScaleResponse from(GradeScale gradeScale) {
        return new GradeScaleResponse(
                gradeScale.getId(),
                gradeScale.getName(),
                gradeScale.getMinScore(),
                gradeScale.getMaxScore(),
                gradeScale.getGradeLabel(),
                gradeScale.getRemark()
        );
    }
}