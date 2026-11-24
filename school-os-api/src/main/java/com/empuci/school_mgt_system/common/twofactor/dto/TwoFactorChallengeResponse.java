package com.empuci.school_mgt_system.common.twofactor.dto;

import java.time.Instant;

/** Returned instead of tokens when a password was correct but 2FA is required. */
public record TwoFactorChallengeResponse(
        boolean requiresTwoFactor,
        String challengeToken,
        long expiresIn
) {
}
