package com.empuci.school_mgt_system.modules.academic.dto.request;
import jakarta.validation.constraints.NotBlank;

public record SubjectCreateRequest(
        @NotBlank(message = "Subject name is required") String name,
        @NotBlank(message = "Subject code is required") String code
) {}