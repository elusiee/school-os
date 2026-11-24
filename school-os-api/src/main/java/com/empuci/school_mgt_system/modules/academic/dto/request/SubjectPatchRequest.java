package com.empuci.school_mgt_system.modules.academic.dto.request;

import jakarta.validation.constraints.Size;

public record SubjectPatchRequest(
        @Size(min = 1, max = 100) String name,
        @Size(min = 1, max = 20) String code,
        Boolean isActive) {}
