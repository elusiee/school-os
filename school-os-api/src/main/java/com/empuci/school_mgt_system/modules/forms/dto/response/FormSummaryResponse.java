package com.empuci.school_mgt_system.modules.forms.dto.response;

import com.empuci.school_mgt_system.modules.forms.enums.FormAccessMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormAudienceMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormPurpose;
import com.empuci.school_mgt_system.modules.forms.enums.FormStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FormSummaryResponse(
        UUID id,
        FormPurpose purpose,
        String slug,
        String title,
        String description,
        FormStatus status,
        FormAccessMode accessMode,
        FormAudienceMode audienceMode,
        List<FormRoleSummaryResponse> targetRoles,
        int schemaVersion,
        Instant opensAt,
        Instant closesAt
) {
}
