package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

public record CmsMediaUploadRequest(
        String altText,
        String caption,
        Boolean publishImmediately
) {}