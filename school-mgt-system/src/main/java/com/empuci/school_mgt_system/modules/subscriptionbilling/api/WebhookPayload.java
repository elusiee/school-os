package com.empuci.school_mgt_system.modules.subscriptionbilling.api;

import java.util.Map;

/**
 * Normalized webhook event. Providers map their own payloads into this shape so
 * settlement code never knows which provider sent the event.
 */
public record WebhookPayload(
        String event,
        String reference,
        String status,
        Map<String, Object> raw
) {
}
