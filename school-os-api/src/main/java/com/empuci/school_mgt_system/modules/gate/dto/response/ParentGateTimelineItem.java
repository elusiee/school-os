package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ParentGateTimelineItem(
        UUID id,
        String eventType,
        Instant eventTime,
        String status,
        String classification,
        String collectorName,
        String collectorRelationship
) {}
