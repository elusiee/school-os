package com.empuci.school_mgt_system.modules.grading.dto;

import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import java.util.List;

public record ConfigureWeightsResult(
        List<AssessmentConfig> configs,
        int created,
        int updated,
        int unchanged
) {}