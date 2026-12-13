package com.empuci.school_mgt_system.modules.identity.dto.response;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPreloaderResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformThemeResponse;

public record PublicConfigResponse(boolean recaptchaEnabled,
                                   String recaptchaSiteKey,
                                   PlatformThemeResponse theme,
                                   PlatformPreloaderResponse preloader,
                                   SchoolPreloaderConfigResponse schoolPreloader) {

    /** Backwards-compatible constructor preserving existing 3-arg callers. */
    public PublicConfigResponse(boolean recaptchaEnabled,
                                String recaptchaSiteKey,
                                PlatformThemeResponse theme) {
        this(recaptchaEnabled, recaptchaSiteKey, theme, null, null);
    }
}
