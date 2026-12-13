package com.empuci.school_mgt_system.modules.careers.evaluation.dto;

import jakarta.validation.constraints.NotBlank;

public record EvaluationSubmitRequest(
        @NotBlank String overallComment
) {}
