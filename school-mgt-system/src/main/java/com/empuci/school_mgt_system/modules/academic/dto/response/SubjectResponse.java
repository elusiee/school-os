package com.empuci.school_mgt_system.modules.academic.dto.response;

import java.util.UUID;

/**
 * Immutable response projection for subjects.
 * The owning organization is never serialized.
 */
public record SubjectResponse(
        UUID id,
        String name,
        String code,
        Boolean isActive
) {}
