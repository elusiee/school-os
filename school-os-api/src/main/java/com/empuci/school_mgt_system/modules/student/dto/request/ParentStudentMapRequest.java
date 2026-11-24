
package com.empuci.school_mgt_system.modules.student.dto.request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ParentStudentMapRequest(
        @NotNull(message = "Parent global account userId is required") UUID parentUserId,
        @NotNull(message = "Target student profile ID is required") UUID studentProfileId,
        @NotBlank(message = "Relationship role context (e.g. FATHER) is required") String relationship,
        Boolean isPrimaryContact
) {}
