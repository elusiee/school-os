package com.empuci.school_mgt_system.modules.identity.dto.response;

import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;

import java.util.List;

public record ScopeInfo(
        ScopeType type,
        OrganizationInfo organization,
        BranchInfo branch,
        ClassInfo classInfo,
        ClassSectionInfo classSection,
        SubjectInfo subject,
        List<ResourceInfo> resources
) {}
