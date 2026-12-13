package com.empuci.school_mgt_system.modules.careers.vacancy.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public record CareerVacancyRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 120) String department,
        @Size(max = 120) String jobCategory,
        @NotBlank @Size(max = 50) String employmentType,
        @Size(max = 30) String workMode,
        @Size(max = 200) String location,
        @Size(max = 500) String summary,
        @NotBlank String description,
        String requirements,
        String responsibilities,
        UUID branchId,
        Instant closesAt
) {}
