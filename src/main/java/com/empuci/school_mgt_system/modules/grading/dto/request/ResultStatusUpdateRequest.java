package com.empuci.school_mgt_system.modules.grading.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.util.Map;

public record ResultStatusUpdateRequest(
        @NotBlank(message = "Status string value is required")
        @Pattern(regexp = "DRAFT|FINALIZED", message = "Status must be exactly DRAFT or FINALIZED")
        String status,

        // ◄--- ADDED OPTIONAL SCHEMALESS PAYLOAD FIELDS ---
        Map<String, String> coscholasticMetadata,
        Map<String, Object> performanceMetadata,

        String teacherRemark,
        String principalRemark
) {}
