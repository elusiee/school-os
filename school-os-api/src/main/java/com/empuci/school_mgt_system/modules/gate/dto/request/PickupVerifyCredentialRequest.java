package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PickupVerifyCredentialRequest(
        @NotBlank @Size(max = 80) String credentialId,
        @NotBlank @Size(max = 128) String secret
) {}
