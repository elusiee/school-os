package com.empuci.school_mgt_system.modules.admin.dto.websitecms;

import java.util.UUID;

public record CmsArticlePublishRequest(Long rowVersion, UUID versionId) {}
