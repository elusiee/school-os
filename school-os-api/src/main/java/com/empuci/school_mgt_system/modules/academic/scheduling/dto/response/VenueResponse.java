package com.empuci.school_mgt_system.modules.academic.scheduling.dto.response;

import java.util.UUID;

public record VenueResponse(
        UUID id,
        String name,
        String venueType,
        Integer capacity,
        Boolean isExamVenue,
        Boolean isActive
) {
}
