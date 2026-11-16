package com.empuci.school_mgt_system.modules.forms.dto.response;

import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.enums.FormStatus;

import java.time.Instant;
import java.util.UUID;

public record FormSummaryResponse(
        UUID id,
        FormPurpose purpose,
        String slug,
        String title,
        String description,
        FormStatus status,
        int schemaVersion,
        Instant opensAt,
        Instant closesAt
) {
}
