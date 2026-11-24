package com.empuci.school_mgt_system.modules.admin.dto.response;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformPermission;

import java.util.List;
import java.util.UUID;

public record AuthorizationAssignment(
        UUID roleId,
        String roleName,
        String roleCode,
        List<PermissionView> permissions
) {}
