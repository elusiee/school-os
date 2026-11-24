package com.empuci.school_mgt_system.common.twofactor.dto;

/** Enrollment material shown once. QR codes are generated client-side from {@code otpauthUri}. */
public record TwoFactorSetupResponse(
        String secret,
        String otpauthUri,
        String issuer,
        String account,
        long expiresIn
) {
}
