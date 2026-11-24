package com.empuci.school_mgt_system.modules.identity.repository;

import com.empuci.school_mgt_system.modules.identity.entity.Permission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PermissionRepository extends JpaRepository<Permission, UUID> {
}
