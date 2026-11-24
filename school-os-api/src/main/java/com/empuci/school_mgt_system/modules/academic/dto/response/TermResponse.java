package com.empuci.school_mgt_system.modules.academic.dto.response;

import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Immutable response projection for terms.
 * The owning session is represented by its id so serialization never walks a
 * lazy association after the transaction has closed.
 */
public record TermResponse(
        UUID id,
        String name,
        TermStatus status,
        LocalDate startDate,
        LocalDate endDate,
        Integer sequence,
        UUID academicSessionId
) {}
