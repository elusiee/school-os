package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotEmpty;
import java.util.Set;
import java.util.UUID;

public record PlatformRolePermissionsUpdateRequest(
        @NotEmpty(message = "Permission ID collection cannot be empty") Set<UUID> permissionIds
) {}
