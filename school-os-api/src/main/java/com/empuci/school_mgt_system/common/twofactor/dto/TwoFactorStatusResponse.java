package com.empuci.school_mgt_system.common.twofactor.dto;

import java.time.Instant;

/**
 * Account 2FA state. Never includes the secret or recovery codes.
 *
 * @param enrollmentRequired advisory flag, used when admin enforcement is on
 */
public record TwoFactorStatusResponse(
        boolean enabled,
        boolean pendingEnrollment,
        Instant enabledAt,
        int recoveryCodesRemaining,
        boolean enrollmentRequired
) {
}
