package com.empuci.school_mgt_system.modules.media.dto.response;

/** logo is null when the school has not chosen one. Fetch it with GET .../branding/logo. */
public record BrandingResponse(AssetResponse logo) {}
