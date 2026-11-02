package com.empuci.school_mgt_system.modules.staff.repository;

import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/**
 * Staff deliberately delegates persistence to the identity repository. This
 * keeps one source of truth for user accounts while giving the staff module a
 * clear persistence boundary.
 */
@Repository
@RequiredArgsConstructor
public class StaffRepository {
    private final UserRepository users;

    public Page<User> findInOrganization(UUID organizationId, Pageable pageable) {
        return users.findStaffByOrganizationId(organizationId, pageable);
    }

    public Page<User> findInBranch(UUID branchId, Pageable pageable) {
        return users.findStaffByOrganizationIdAndBranchId(
                com.empuci.school_mgt_system.security.TenantContext.getOrganizationId(), branchId, pageable);
    }
}
