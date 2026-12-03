package com.empuci.school_mgt_system.modules.finance.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Response DTO for /fee-structures endpoints.
 *
 * The nested Ref structure preserves the JSON shape the frontend already
 * consumes from the raw entity ({ branch: { id, name }, classes: { id, name }, ... })
 * while eliminating the LazyInitializationException risk at serialization time.
 *
 * If the frontend needs additional fields from a related entity (e.g. branch.timezone),
 * add them to the Ref record — do NOT go back to returning the entity.
 */
public record FeeStructureResponse(
        UUID id,
        String name,
        String feeCategory,
        BigDecimal amount,
        Boolean isMandatory,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt,
        Ref branch,
        Ref classes,           // null when fee applies to all classes
        Ref organization,
        Ref academicSession,
        Ref term
) {
    /** Minimal projection of a related entity — only the fields the UI consumes. */
    public record Ref(UUID id, String name) {}
}
