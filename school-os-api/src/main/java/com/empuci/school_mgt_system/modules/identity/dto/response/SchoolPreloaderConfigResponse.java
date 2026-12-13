package com.empuci.school_mgt_system.modules.identity.dto.response;

/**
 * Non-sensitive per-school pre-loader override resolved strictly for the requested schoolSlug.
 */
public record SchoolPreloaderConfigResponse(
        String mode,
        String name,
        String tagline,
        String variant,
        String accentColor,
        Boolean showSchoolLogo,
        Boolean showProgressBar,
        Boolean transitionOnRouteChange,
        String schoolLogo,
        String schoolName
) {
}
