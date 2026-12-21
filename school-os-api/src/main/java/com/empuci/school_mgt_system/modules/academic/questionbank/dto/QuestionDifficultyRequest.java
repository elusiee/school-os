package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QuestionDifficultyRequest(@NotBlank @Size(max = 80) String label) {}
