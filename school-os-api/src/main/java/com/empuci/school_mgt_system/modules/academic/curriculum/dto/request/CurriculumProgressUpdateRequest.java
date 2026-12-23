package com.empuci.school_mgt_system.modules.academic.curriculum.dto.request;

import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgressStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record CurriculumProgressUpdateRequest(
        @NotNull CurriculumProgressStatus status,
        @NotNull @PositiveOrZero Long expectedVersion,
        @Size(max = 1000) String note
) {
}
