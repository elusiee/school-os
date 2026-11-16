package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.Email;

public record PlatformUserPatchRequest(
        String firstName,
        String lastName,
        @Email String email,
        String phone
) {}
