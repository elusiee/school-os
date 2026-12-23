package com.empuci.school_mgt_system.modules.academic.curriculum.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record CurriculumSchemeRequest(
        @NotNull UUID academicSessionId,
        @NotNull UUID termId,
        @NotNull UUID classId,
        @NotNull UUID subjectId,
        @NotNull List<@Valid WeekInput> weeks
) {
}
