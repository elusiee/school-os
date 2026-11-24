package com.empuci.school_mgt_system.modules.forms.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public record FormCreateRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 1000) String description,
        Instant opensAt,
        Instant closesAt,
        Boolean allowMultipleSubmissions,
        @Size(max = 100) List<@Valid FieldCreateRequest> fields
) {
}
