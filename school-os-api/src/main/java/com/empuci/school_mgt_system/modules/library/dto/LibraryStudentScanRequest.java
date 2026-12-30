package com.empuci.school_mgt_system.modules.library.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LibraryStudentScanRequest(
        @NotBlank @Size(max = 2048) String identifier
) {}
