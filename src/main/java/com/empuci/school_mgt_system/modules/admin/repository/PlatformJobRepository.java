package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.PlatformJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface PlatformJobRepository extends JpaRepository<PlatformJob, UUID> {
    List<PlatformJob> findByStatus(String status);
    List<PlatformJob> findByOrganizationId(UUID organizationId);
}
