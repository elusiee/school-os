package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.List;
import java.util.UUID;

public interface CmsAuditLogRepository extends JpaRepository<CmsAuditLog, UUID>, JpaSpecificationExecutor<CmsAuditLog> {

    List<CmsAuditLog> findByOrderByCreatedAtDesc();

    List<CmsAuditLog> findByAdminId(UUID adminId);
}
