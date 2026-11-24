package com.empuci.school_mgt_system.common.twofactor;

import jakarta.servlet.http.HttpServletRequest;

/** Small request helpers shared by the school and admin controllers. */
public final class TwoFactorWebUtils {

    private TwoFactorWebUtils() {
    }

    /**
     * Best-effort client address, matching the rest of the application.
     * Account-scoped limits mean a spoofed header cannot bypass throttling.
     */
    public static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
