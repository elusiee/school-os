
package com.empuci.school_mgt_system.modules.student.dto.request;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.Gender;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record StudentUpdateRequest(
        String firstName,
        String lastName,
        String otherNames,
        Gender gender,
        EnrollmentStatus enrollmentStatus,
        Integer suspendedDays
) {}
