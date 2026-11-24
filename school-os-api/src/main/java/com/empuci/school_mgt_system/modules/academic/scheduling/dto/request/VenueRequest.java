package com.empuci.school_mgt_system.modules.academic.scheduling.dto.request;

import com.empuci.school_mgt_system.modules.academic.scheduling.entity.VenueType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VenueRequest(
        @NotBlank @Size(max = 150) String name,
        @NotNull VenueType venueType,
        @Min(1) Integer capacity,
        Boolean isExamVenue,
        Boolean isActive
) {
}
