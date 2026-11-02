package com.empuci.school_mgt_system.modules.grading.dto.request;

import java.math.BigDecimal;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ResultOverrideRequest(
        @NotNull(message = "Corrected score is required") BigDecimal totalScore,
        @NotNull(message = "Average score value is required") BigDecimal averageScore,
        Integer position,
        String teacherRemark,
        String principalRemark,
        @NotBlank(message = "A detailed audit note explanation is required for manual overrides") String reason
) {}