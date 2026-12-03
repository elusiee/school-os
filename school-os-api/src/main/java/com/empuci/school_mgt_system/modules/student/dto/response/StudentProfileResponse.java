package com.empuci.school_mgt_system.modules.student.dto.response;

import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.Gender;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Whitelisted response projection for student profiles.
 *
 * Nested associations are reduced to {id, name} summaries (or an id for the
 * organization) so the JSON contract stays stable without triggering lazy
 * loading outside the service transaction. Parent mappings and bills are
 * deliberately excluded.
 */
public record StudentProfileResponse(
        UUID id,
        String admissionNumber,
        String firstName,
        String lastName,
        String otherNames,
        LocalDate dateOfBirth,
        Gender gender,
        EnrollmentStatus enrollmentStatus,
        Boolean isArchived,
        LocalDate admissionDate,
        Ref branch,
        Ref currentClassSection,
        UUID organizationId,
        Map<String, Object> customFields,
        String profilePhotoUrl
) {
    public record Ref(UUID id, String name) {}

    public StudentProfileResponse withCustomFields(Map<String, Object> customFields) {
        return new StudentProfileResponse(id, admissionNumber, firstName, lastName, otherNames, dateOfBirth,
                gender, enrollmentStatus, isArchived, admissionDate, branch, currentClassSection, organizationId,
                customFields, profilePhotoUrl);
    }
}
