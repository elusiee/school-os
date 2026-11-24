package com.empuci.school_mgt_system.modules.student.dto.request;

import com.empuci.school_mgt_system.modules.student.entity.Gender;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record StudentUpdateRequest(
        @Size(max = 100) String firstName,
        @Size(max = 100) String lastName,
        @Size(max = 100) String otherNames,
        Gender gender,
        EnrollmentStatus enrollmentStatus,
        @Min(0) @Max(365) Integer suspendedDays,
        @Size(max = 100) Map<String, Object> customFields
) {}
