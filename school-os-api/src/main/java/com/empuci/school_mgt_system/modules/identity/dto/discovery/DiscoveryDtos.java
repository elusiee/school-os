package com.empuci.school_mgt_system.modules.identity.dto.discovery;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** Request/response contracts for the pre-authentication discovery endpoints. */
public final class DiscoveryDtos {

    private DiscoveryDtos() {}

    public record StartRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @Size(max = 4096) String recaptchaToken
    ) {}

    public record VerifyRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Pattern(regexp = "\\d{6}") String code
    ) {}

    public record SchoolsRequest(@NotBlank @Email @Size(max = 254) String email) {}

    public record SelectRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotNull UUID schoolId,
            @NotBlank @Size(max = 2048) String selectionToken
    ) {}

    public record StartResponse(String message, int expiresIn) {}

    public record VerifyResponse(String discoveryToken, int expiresIn) {}

    public record DiscoveredSchool(
            UUID schoolId,
            String schoolName,
            String schoolSlug,
            String logoUrl,
            String selectionToken
    ) {}

    public record SchoolsResponse(List<DiscoveredSchool> schools) {}

    public record SelectResponse(String schoolSlug, String schoolName) {}
}
