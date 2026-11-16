package com.empuci.school_mgt_system.modules.identity.dto.response;

public record PublicConfigResponse(boolean recaptchaEnabled, String recaptchaSiteKey) {}
