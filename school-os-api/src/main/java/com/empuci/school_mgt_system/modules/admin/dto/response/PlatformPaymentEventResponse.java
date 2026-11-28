package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Sanitized view of a webhook/idempotency ledger entry. {@code safePayload} is an
 * allowlist projection of the original payload: webhook secrets, keys, tokens,
 * signatures and all unrecognised fields are dropped before serialization.
 */
public record PlatformPaymentEventResponse(
        UUID id,
        String provider,
        String providerReference,
        String status,
        OffsetDateTime processedAt,
        OffsetDateTime createdAt,
        String processingInfo,
        Map<String, Object> safePayload
) {}
