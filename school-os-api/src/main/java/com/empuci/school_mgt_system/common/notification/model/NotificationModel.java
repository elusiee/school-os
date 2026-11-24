package com.empuci.school_mgt_system.common.notification.model;

import com.empuci.school_mgt_system.common.notification.dto.EmailContext;

import java.util.Map;

public record NotificationModel(
        String recipientEmail,
        EmailContext context,
        String customSubject, // Pass null to fall back to the default context subject
        Map<String, Object> templateVariables
) {}
