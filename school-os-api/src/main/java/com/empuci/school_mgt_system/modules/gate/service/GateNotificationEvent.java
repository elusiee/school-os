package com.empuci.school_mgt_system.modules.gate.service;

import java.time.Instant;
import java.util.UUID;

public record GateNotificationEvent(
        UUID organizationId,
        UUID branchId,
        UUID studentId,
        String studentName,
        String eventType,
        Instant eventTime,
        UUID recipientUserId) {

    public GateNotificationEvent(
            UUID organizationId, UUID branchId, UUID studentId,
            String studentName, String eventType, Instant eventTime) {
        this(organizationId, branchId, studentId, studentName, eventType, eventTime, null);
    }
}
