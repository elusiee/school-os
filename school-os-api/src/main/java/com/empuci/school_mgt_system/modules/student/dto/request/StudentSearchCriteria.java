package com.empuci.school_mgt_system.modules.student.dto.request;

import java.time.LocalDate;
import java.util.UUID;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record StudentSearchCriteria(
        @Size(max = 100) String nameOrId,             // Matches first_name, last_name, or admission_number
        UUID branchId,               // Admin-driven branch picker filter
        UUID classId,                // Filters down to full class levels (e.g., Primary 1)
        UUID classSectionId,         // Filters down to structural class arms (e.g., JSS1-A)
        @Pattern(regexp = "^[A-Za-z_]{1,30}$") String enrollmentStatus,     // ACTIVE, GRADUATED, WITHDRAWN, SUSPENDED, EXPELLED SUSPENDED, EXPELLED
        LocalDate admissionDateFrom, // Range filter tracking registration date
        LocalDate admissionDateTo,
        Boolean hasLinkedParent,     // Filters based on parent link rows mapping state
        @Pattern(regexp = "^[A-Za-z_]{1,30}$") String attendanceStatus,     // PRESENT, ABSENT, LATE, EXCUSED (Checked via active term summary registers)
        @Pattern(regexp = "^[A-Za-z_]{1,30}$") String financialStatus       // PAID, UNPAID, PARTIALLY_PAID (Checked via balanceDue matrices)
) {}