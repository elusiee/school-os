package com.empuci.school_mgt_system.modules.academic.dto.request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ClassSectionCreateRequest(
        @NotNull(message = "Class level ID is required") UUID classId,
        @NotNull(message = "Academic session ID is required") UUID academicSessionId,
        @NotBlank(message = "Section name is required") String name,
        UUID classTeacherId,
        Integer capacity
) {}