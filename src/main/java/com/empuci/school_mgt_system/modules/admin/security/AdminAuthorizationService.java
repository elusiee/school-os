package com.empuci.school_mgt_system.modules.admin.security;

import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminPermissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * FIX (support-ticketing patch): permissions used to be looked up with
 * findPermissionsByRoleId(adminId), i.e. the ADMIN's id was used as a ROLE id,
 * which never matches anything, so every platform admin ended up with zero
 * authorities. Permissions are now resolved admin -> roles -> permissions.
 */
@Service
@RequiredArgsConstructor
@Transactional(value = "adminTransactionManager", readOnly = true)
public class AdminAuthorizationService {

    private final PlatformAdminPermissionRepository permissionRepository;

    public Set<String> getAdminPermissions(UUID adminId) {
        Set<String> codes = permissionRepository.findPermissionCodesByAdminId(adminId);
        return codes == null ? new HashSet<>() : new HashSet<>(codes);
    }
}
