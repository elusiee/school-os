package com.empuci.school_mgt_system.modules.academic.dto.response;

import com.empuci.school_mgt_system.modules.academic.entity.SectionCategory;

import java.util.UUID;

/**
 * Immutable response projection for class levels.
 * The organization and class-section collections are intentionally omitted.
 */
public record ClassesResponse(
        UUID id,
        SectionCategory sectionCategory,
        String name,
        Integer sequence,
        Boolean isActive
) {}
