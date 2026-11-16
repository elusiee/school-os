package com.empuci.school_mgt_system.modules.organization.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record OrganizationUpdateRequest(
        @NotBlank(message = "Organization name is required")
        @Size(min = 1, max = 200, message = "Name must be 1-200 characters")
        @Pattern(regexp = "^[\\p{L}\\p{N}\\s'&.\\-]+$",
                message = "Name contains invalid characters")
        String name,
//        String slug,
        @Size(max = 500)
        String address,
        @Pattern(regexp = "^\\+?[0-9]{7,20}$", message = "Invalid phone number")
        String phone,
        @Email(message = "Invalid email format")
        @Size(max = 254)
        String email,
        @Valid
        BrandingConfig brandingConfig
) {}
