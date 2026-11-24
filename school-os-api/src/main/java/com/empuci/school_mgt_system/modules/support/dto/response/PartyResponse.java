package com.empuci.school_mgt_system.modules.support.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.UUID;

/** A person or place referenced by a ticket. Email is only filled for platform viewers. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PartyResponse(UUID id, String name, String email) {
    public static PartyResponse of(UUID id, String name) {
        return id == null ? null : new PartyResponse(id, name, null);
    }
}
