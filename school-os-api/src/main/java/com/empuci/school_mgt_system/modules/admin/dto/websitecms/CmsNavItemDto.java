package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

import java.util.UUID;

public record CmsNavItemDto(
        UUID id,
        String label,
        String url,
        String target,
        Integer orderIdx,
        UUID parentId,
        Boolean visible
) {}