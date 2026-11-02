package com.empuci.school_mgt_system.modules.academic.dto.request;

import com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

/** One operation per student/date/scope, with a stable UUID generated on the client. */
public record AttendanceSyncRequest(
        @NotNull UUID operationId,
        @NotNull UUID classSectionId,
        @NotNull UUID studentProfileId,
        @NotNull LocalDate date,
        UUID subjectId,
        @NotNull AttendanceStatus status,
        /** null=create only, otherwise update exactly this revision. */
        Long expectedRevision
) {}
