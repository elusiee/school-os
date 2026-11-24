package com.empuci.school_mgt_system.modules.admin.dto.request;

/**
 * Full platform theme update payload. Colors and fonts are validated by
 * {@link com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService};
 * omitted fields keep their current value.
 */
public record PlatformThemeRequest(
        String productName,
        String primaryColor,
        String accentColor,
        String secondaryColor,
        String backgroundColor,
        String sidebarColor,
        String fontFamily
) {
}
