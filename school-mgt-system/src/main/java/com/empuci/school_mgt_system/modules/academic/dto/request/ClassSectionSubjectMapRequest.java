package com.empuci.school_mgt_system.modules.academic.dto.request;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ClassSectionSubjectMapRequest(
        @NotNull(message = "Subject ID is required") UUID subjectId,
        UUID teacherId
) {}