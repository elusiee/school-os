package com.empuci.school_mgt_system.modules.grading.dto;

import com.empuci.school_mgt_system.modules.grading.dto.response.AssessmentConfigResponse;

import java.util.List;

public record ConfigureWeightsResult(
        List<AssessmentConfigResponse> configs,
        int created,
        int updated,
        int unchanged
) {}
