package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

import tools.jackson.databind.JsonNode;

import java.util.UUID;

public record CmsNavItemUpsertRequest(
        String label,
        String url,
        String target,
        Integer orderIdx,
        UUID parentId,
        Boolean visible
) {}