package com.empuci.school_mgt_system.modules.forms.dto.request;

import com.empuci.school_mgt_system.modules.forms.enums.FormAccessMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormAudienceMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FormCreateRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 1000) String description,
        Instant opensAt,
        Instant closesAt,
        Boolean allowMultipleSubmissions,
        @Size(max = 100) List<@Valid FieldCreateRequest> fields,
        FormAccessMode accessMode,
        FormAudienceMode audienceMode,
        @Size(max = 200) List<UUID> targetRoleIds
) {
    public FormCreateRequest(String title, String description, Instant opensAt, Instant closesAt,
                             Boolean allowMultipleSubmissions, List<FieldCreateRequest> fields) {
        this(title, description, opensAt, closesAt, allowMultipleSubmissions, fields, null, null, null);
    }
}
