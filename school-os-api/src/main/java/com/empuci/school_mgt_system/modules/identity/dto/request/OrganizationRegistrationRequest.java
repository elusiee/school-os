package com.empuci.school_mgt_system.modules.identity.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record OrganizationRegistrationRequest(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9]+(?:-[A-Za-z0-9]+)*") String schoolSlug,
        @NotBlank String organizationName,
        String address,
        String phone,
        @Email @NotBlank String email,
        @Email @NotBlank String ownerEmail,
        @NotBlank @Size(min = 8, max = 72) String ownerPassword,
        @NotBlank String ownerFirstName,
        @NotBlank String ownerLastName,
        String ownerOtherNames,
        String ownerPhone,
        @NotBlank
        String recaptchaToken,
        UUID planId
) {
}