package com.empuci.school_mgt_system.common.notification;

import java.util.UUID;

public record NotificationEvent(
        UUID userId,
        String destinationEmail,
        String title,
        String message,
        boolean sendEmail,
        boolean sendInApp
) {}
