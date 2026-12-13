package com.empuci.school_mgt_system.modules.careers.evaluation.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record EvaluationAssignmentRequest(
        @NotNull UUID templateVersionId
) {}
