package com.empuci.school_mgt_system.modules.media.repository;

import com.empuci.school_mgt_system.modules.media.entity.RestrictedAttachment;
import com.empuci.school_mgt_system.modules.media.enums.RestrictedAttachmentDomain;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RestrictedAttachmentRepository extends JpaRepository<RestrictedAttachment, UUID> {

    Optional<RestrictedAttachment> findByIdAndOrganizationIdAndDeletedAtIsNull(UUID id, UUID organizationId);

    List<RestrictedAttachment> findByOrganizationIdAndDomainAndOwnerEntityTypeAndOwnerEntityIdAndDeletedAtIsNullOrderByCreatedAtDesc(
            UUID organizationId,
            RestrictedAttachmentDomain domain,
            String ownerEntityType,
            UUID ownerEntityId
    );

    @Query("SELECT COALESCE(SUM(a.sizeBytes), 0) FROM RestrictedAttachment a WHERE a.organizationId = :organizationId AND a.deletedAt IS NULL")
    long totalActiveBytesForOrganization(@Param("organizationId") UUID organizationId);
}
