package com.empuci.school_mgt_system.modules.grading.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ScoreResponse(UUID id, UUID studentProfileId, UUID assessmentConfigId,
                            UUID classSectionId, BigDecimal scoreEarned,
                            UUID recordedBy, boolean submitted, Instant recordedAt, Instant updatedAt) {}
