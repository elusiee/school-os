package com.empuci.school_mgt_system.modules.grading.dto;
import java.math.BigDecimal;
import java.util.List;

public record SubjectResult(
        String subjectName,
        List<ScoreLine> items,
        BigDecimal weightedTotal,
        String gradeLabel
) {}