package com.empuci.school_mgt_system.modules.careers.recruitment.dto;
import java.time.Instant;
import java.util.UUID;
public record SchoolApplicationReviewResponse(UUID id, UUID reviewerId, String recommendation, String feedback, Instant createdAt) {}
