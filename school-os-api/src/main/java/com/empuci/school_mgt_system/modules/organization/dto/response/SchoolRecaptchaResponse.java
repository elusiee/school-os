package com.empuci.school_mgt_system.modules.organization.dto.response;

/**
 * School-level reCAPTCHA setting plus the platform-admin gate state.
 */
public record SchoolRecaptchaResponse(
        boolean platformEnabled,
        boolean schoolEnabled,
        boolean active
) {
}
