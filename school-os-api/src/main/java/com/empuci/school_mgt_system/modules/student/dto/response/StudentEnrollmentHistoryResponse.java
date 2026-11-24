package com.empuci.school_mgt_system.modules.student.dto.response;

import java.time.Instant;
import java.util.UUID;

/**
 * Response projection for enrollment-history rows.
 * Relations are exposed as minimal summaries instead of JPA entities, which
 * removes the recursion / lazy-initialization risk from this endpoint.
 */
public record StudentEnrollmentHistoryResponse(
        UUID id,
        Instant transferredAt,
        StudentRef studentProfile,
        Ref classSection,
        Ref academicSession
) {
    public record StudentRef(UUID id, String admissionNumber) {}
    public record Ref(UUID id, String name) {}
}
