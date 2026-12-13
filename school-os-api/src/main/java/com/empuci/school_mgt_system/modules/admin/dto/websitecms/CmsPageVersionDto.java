package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record CmsPageVersionDto(
        UUID id,
        Integer versionNo,
        String status,
        String createdAt,
        UUID createdBy,
        JsonNode blocksJson
) {}