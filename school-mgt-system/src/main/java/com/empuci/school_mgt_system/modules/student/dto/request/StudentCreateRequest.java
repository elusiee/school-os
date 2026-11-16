package com.empuci.school_mgt_system.modules.student.dto.request;

import com.empuci.school_mgt_system.modules.student.entity.Gender;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.UUID;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record StudentCreateRequest(
        // Required only when the school types admission numbers by hand. With automatic numbering it is ignored.
        String admissionNumber,
        @NotBlank(message = "First name is required") String firstName,
        @NotBlank(message = "Last name is required") String lastName,
        String otherNames,
        @NotNull(message = "Date of birth is required") LocalDate dateOfBirth,
        @NotNull(message = "Gender orientation is required") Gender gender,
        UUID classSectionId,
        @NotNull(message = "Admission registration date is required") LocalDate admissionDate,
        @NotNull(message = "Active term ID context is required for initial billing calculations") UUID termId,
        @Size(max = 100) Map<String, Object> customFields
) {}