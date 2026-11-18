package com.empuci.school_mgt_system.common.twofactor.dto;

import java.util.List;

/** Plaintext recovery codes, returned exactly once after generation. */
public record TwoFactorRecoveryCodesResponse(
        List<String> recoveryCodes
) {
}
