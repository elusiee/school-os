package com.empuci.school_mgt_system.modules.academic.curriculum.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubtopicInput(
        @NotBlank @Size(max = 240) String title,
        @Size(max = 10000) String description,
        @Size(max = 10000) String teachingNotes
) {
}
