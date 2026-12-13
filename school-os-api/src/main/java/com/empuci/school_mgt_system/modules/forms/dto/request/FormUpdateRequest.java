package com.empuci.school_mgt_system.modules.forms.dto.request;

import com.empuci.school_mgt_system.modules.forms.enums.FormAccessMode;
import com.empuci.school_mgt_system.modules.forms.enums.FormAudienceMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Full replacement of a standalone form's metadata (a null date clears it). */
public record FormUpdateRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 1000) String description,
        Instant opensAt,
        Instant closesAt,
        @NotNull Boolean allowMultipleSubmissions,
        FormAccessMode accessMode,
        FormAudienceMode audienceMode,
        @Size(max = 200) List<UUID> targetRoleIds
) {
    public FormUpdateRequest(String title, String description, Instant opensAt, Instant closesAt,
                             Boolean allowMultipleSubmissions) {
        this(title, description, opensAt, closesAt, allowMultipleSubmissions, null, null, null);
    }
}
