package com.empuci.school_mgt_system.modules.admin.dto.request;

/**
 * Platform-wide pre-loader configuration update payload.
 * Omitted (null) fields retain their current stored value.
 * Set {@code accentColor} to an empty string to clear an explicit override and use the theme brand color.
 */
public record PlatformPreloaderRequest(
        Boolean enabled,
        String name,
        String tagline,
        String variant,
        Boolean showProgressBar,
        Boolean transitionOnRouteChange,
        String accentColor
) {
}
