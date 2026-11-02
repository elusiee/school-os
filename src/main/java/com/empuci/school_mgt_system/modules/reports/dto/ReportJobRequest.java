package com.empuci.school_mgt_system.modules.reports.dto;
import jakarta.validation.constraints.NotBlank;
public record ReportJobRequest(@NotBlank String reportType, String parameters) {}
