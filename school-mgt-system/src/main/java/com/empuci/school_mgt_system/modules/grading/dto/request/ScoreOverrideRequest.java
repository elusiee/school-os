package com.empuci.school_mgt_system.modules.grading.dto.request;

import java.math.BigDecimal;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ScoreOverrideRequest(
        @NotNull(message = "Corrected score is required") BigDecimal newScore,
        String remark,
        @NotBlank(message = "A detailed audit note explanation is required for manual overrides") String reason
) {}