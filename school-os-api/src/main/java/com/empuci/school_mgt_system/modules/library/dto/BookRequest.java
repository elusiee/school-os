package com.empuci.school_mgt_system.modules.library.dto;

import jakarta.validation.constraints.*;

public record BookRequest(
        @NotBlank @Size(max = 255) String title,
        @Size(max = 100) String author,
        @Size(max = 30) String isbn,
        @Size(max = 100) String category,
        @Min(0) @Max(3000) Integer publishedYear,
        @NotNull @Min(1) @Max(100000) Integer totalCopies
) {}
