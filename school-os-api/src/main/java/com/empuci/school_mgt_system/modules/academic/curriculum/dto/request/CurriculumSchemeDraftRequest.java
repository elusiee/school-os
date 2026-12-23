package com.empuci.school_mgt_system.modules.academic.curriculum.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record CurriculumSchemeDraftRequest(
        @NotNull List<@Valid WeekInput> weeks
) {
}
