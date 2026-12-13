package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsContactOutbox;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.UUID;

public interface CmsContactOutboxRepository extends JpaRepository<CmsContactOutbox, UUID>, JpaSpecificationExecutor<CmsContactOutbox> {

    List<CmsContactOutbox> findByStatus(String status);

    @Query("SELECT o FROM CmsContactOutbox o WHERE o.status = 'PENDING' OR (o.status = 'FAILED' AND o.attemptCount < o.maxAttempts)")
    List<CmsContactOutbox> findRetryable();

    boolean existsById(UUID id);
}