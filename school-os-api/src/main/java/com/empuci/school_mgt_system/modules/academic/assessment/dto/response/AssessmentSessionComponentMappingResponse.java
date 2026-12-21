package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.grading.entity.AssessmentAggregationPolicy;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentDeliveryMode;

import java.util.UUID;

public record AssessmentSessionComponentMappingResponse(
        UUID classSectionId,
        UUID assessmentConfigId,
        String assessmentConfigName,
        AssessmentDeliveryMode deliveryMode,
        AssessmentAggregationPolicy aggregationPolicy
) {
}
