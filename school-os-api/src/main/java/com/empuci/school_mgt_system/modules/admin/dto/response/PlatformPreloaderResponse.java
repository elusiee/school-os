package com.empuci.school_mgt_system.modules.admin.dto.response;

/**
 * Global, non-sensitive platform pre-loader configuration served via admin settings and /public/config.
 */
public record PlatformPreloaderResponse(
        boolean enabled,
        String name,
        String tagline,
        String variant,
        boolean showProgressBar,
        boolean transitionOnRouteChange,
        String accentColor
) {
}
