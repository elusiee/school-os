package com.empuci.school_mgt_system.modules.admin.dto.response;

/**
 * Global, non-sensitive platform branding shown on public login/config screens.
 */
public record PlatformThemeResponse(
        String productName,
        String primaryColor,
        String accentColor,
        String secondaryColor,
        String backgroundColor,
        String sidebarColor,
        String fontFamily
) {
}
