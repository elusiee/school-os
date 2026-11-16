package com.empuci.school_mgt_system.modules.forms.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Full replacement of a standalone form's metadata (a null date clears it). */
public record FormUpdateRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 1000) String description,
        Instant opensAt,
        Instant closesAt,
        @NotNull Boolean allowMultipleSubmissions
) {
}
