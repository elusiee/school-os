package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;

public record ParentPickupCredentialResponse(
        String credentialCode,
        String credentialSecret,
        Instant expiresAt
) {}
