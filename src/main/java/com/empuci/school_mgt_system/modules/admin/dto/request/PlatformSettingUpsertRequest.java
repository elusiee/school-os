package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PlatformSettingUpsertRequest(
        @NotBlank(message = "Setting key cannot be blank") String settingKey,
        String settingValue,
        String description,
        @NotNull Boolean isSensitive
) {}