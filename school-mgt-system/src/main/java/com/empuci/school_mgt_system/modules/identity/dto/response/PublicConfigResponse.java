package com.empuci.school_mgt_system.modules.identity.dto.response;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformThemeResponse;

public record PublicConfigResponse(boolean recaptchaEnabled,
                                   String recaptchaSiteKey,
                                   PlatformThemeResponse theme) {
}
