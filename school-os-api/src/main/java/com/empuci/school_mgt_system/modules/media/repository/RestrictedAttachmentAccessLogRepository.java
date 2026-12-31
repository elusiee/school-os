package com.empuci.school_mgt_system.modules.media.repository;

import com.empuci.school_mgt_system.modules.media.entity.RestrictedAttachmentAccessLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RestrictedAttachmentAccessLogRepository extends JpaRepository<RestrictedAttachmentAccessLog, UUID> {
    List<RestrictedAttachmentAccessLog> findByOrganizationIdAndAttachmentIdOrderByCreatedAtDesc(
            UUID organizationId, UUID attachmentId);
}
