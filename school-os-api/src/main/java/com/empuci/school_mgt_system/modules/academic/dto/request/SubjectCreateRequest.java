package com.empuci.school_mgt_system.modules.academic.dto.request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubjectCreateRequest(
        @NotBlank(message = "Subject name is required") @Size(max = 100) String name,
        @NotBlank(message = "Subject code is required") @Size(max = 20) String code
) {}