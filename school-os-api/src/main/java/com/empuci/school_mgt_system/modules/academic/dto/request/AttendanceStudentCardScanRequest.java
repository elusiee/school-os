package com.empuci.school_mgt_system.modules.academic.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record AttendanceStudentCardScanRequest(
        @NotBlank @Size(max = 2048) String token,
        @NotNull UUID classSectionId,
        UUID subjectId
) {}
