package com.empuci.school_mgt_system.modules.careers.evaluation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record EvaluationDraftSaveRequest(
        @NotEmpty @Valid List<EvaluationScoreItemRequest> scores
) {}
