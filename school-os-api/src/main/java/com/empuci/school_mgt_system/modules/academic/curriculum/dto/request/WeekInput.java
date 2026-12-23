package com.empuci.school_mgt_system.modules.academic.curriculum.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record WeekInput(
        @NotBlank @Size(max = 100) String label,
        @Size(max = 4000) String description,
        @NotNull List<@Valid TopicInput> topics
) {
}
