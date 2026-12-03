package com.empuci.school_mgt_system.modules.identity.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.Map;

public record UserResponse(
        UUID id,
        UUID organizationId,
        String email,
        String firstName,
        String lastName,
        String otherNames,
        String phone,
        String temporaryPassword,
        Boolean isActive,
        Boolean isArchived,
        OffsetDateTime createdAt,
        Map<String, Object> customFields
) {
    /** Backwards-compatible constructor for responses that do not track archive state. */
    public UserResponse(UUID id, UUID organizationId, String email, String firstName, String lastName,
                        String otherNames, String phone, String temporaryPassword, Boolean isActive,
                        OffsetDateTime createdAt, Map<String, Object> customFields) {
        this(id, organizationId, email, firstName, lastName, otherNames, phone, temporaryPassword, isActive,
                false, createdAt, customFields);
    }

    /** For responses that do not carry custom fields (lists, password reset). */
    public UserResponse(UUID id, UUID organizationId, String email, String firstName, String lastName,
                        String otherNames, String phone, String temporaryPassword, Boolean isActive,
                        OffsetDateTime createdAt) {
        this(id, organizationId, email, firstName, lastName, otherNames, phone, temporaryPassword, isActive,
                false, createdAt, null);
    }

    public UserResponse withCustomFields(Map<String, Object> customFields) {
        return new UserResponse(id, organizationId, email, firstName, lastName, otherNames, phone,
                temporaryPassword, isActive, isArchived, createdAt, customFields);
    }
}
