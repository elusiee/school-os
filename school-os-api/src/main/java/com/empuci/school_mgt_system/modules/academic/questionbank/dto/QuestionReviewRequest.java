package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QuestionReviewRequest(
        @NotBlank @Size(max = 2000) String reason
) {}
