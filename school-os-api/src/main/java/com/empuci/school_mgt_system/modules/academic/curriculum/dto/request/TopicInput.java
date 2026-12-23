package com.empuci.school_mgt_system.modules.academic.curriculum.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record TopicInput(
        @NotBlank @Size(max = 240) String title,
        @Size(max = 10000) String description,
        @Size(max = 10000) String teachingNotes,
        @NotNull List<@Valid SubtopicInput> subtopics
) {
}
