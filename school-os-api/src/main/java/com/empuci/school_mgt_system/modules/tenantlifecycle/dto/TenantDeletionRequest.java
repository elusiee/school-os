package com.empuci.school_mgt_system.modules.tenantlifecycle.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Confirmation payload for scheduling or forcing a deletion.
 *
 * <p>{@code confirmSlug} is checked on the server against the real school address; the typed name
 * is a deliberate speed bump, not just a UI decoration. {@code password} and, when enrolled,
 * {@code code} re-authenticate the person making the decision.</p>
 */
public record TenantDeletionRequest(
        @NotBlank @Size(max = 120) String confirmSlug,
        @Size(max = 500) String reason,
        @NotBlank String password,
        String code
) {
}
