package com.empuci.school_mgt_system.modules.forms.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PublicFormResponse(
        UUID id,
        String title,
        String description,
        boolean allowMultipleSubmissions,
        Instant opensAt,
        Instant closesAt,
        List<PublicFormFieldResponse> fields
) {
}
