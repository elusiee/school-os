package com.empuci.school_mgt_system.modules.academic.dto.request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record ClassSectionCreateRequest(
        @NotNull(message = "Class level ID is required") UUID classId,
        @NotNull(message = "Academic session ID is required") UUID academicSessionId,
        @NotBlank(message = "Section name is required") @Size(max = 100) String name,
        UUID classTeacherId,
        @Min(1) @Max(1000) Integer capacity
) {}