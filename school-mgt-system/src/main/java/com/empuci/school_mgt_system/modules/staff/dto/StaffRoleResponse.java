package com.empuci.school_mgt_system.modules.staff.dto;
import com.empuci.school_mgt_system.modules.identity.entity.ScopeType;
import java.util.UUID;
public record StaffRoleResponse(UUID assignmentId, UUID userId, UUID roleId,
                                String roleName, ScopeType scopeType, UUID branchId) {}
