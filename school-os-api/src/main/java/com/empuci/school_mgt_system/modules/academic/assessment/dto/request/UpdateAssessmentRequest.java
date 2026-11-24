package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentType;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record UpdateAssessmentRequest(
        @Size(max = 180) String name,
        AssessmentType assessmentType,
        String description,
        LocalDate startDate,
        LocalDate endDate,
        List<UUID> classSectionIds,
        Boolean isActive
) {
}
