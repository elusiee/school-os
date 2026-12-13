package com.empuci.school_mgt_system.modules.careers.recruitment.dto;
import java.time.Instant;
import java.util.UUID;
public record SchoolApplicationNoteResponse(UUID id, UUID authorId, String note, Instant createdAt) {}
