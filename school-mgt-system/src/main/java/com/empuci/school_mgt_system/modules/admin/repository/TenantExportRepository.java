package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.TenantExport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TenantExportRepository extends JpaRepository<TenantExport, UUID> {

    List<TenantExport> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    Optional<TenantExport> findFirstByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    Optional<TenantExport> findFirstByOrganizationIdAndStatusOrderByCreatedAtDesc(
            UUID organizationId, String status);

    Optional<TenantExport> findFirstByOrganizationIdAndKindAndStatusOrderByCreatedAtDesc(
            UUID organizationId, String kind, String status);

    boolean existsByOrganizationIdAndStatus(UUID organizationId, String status);

    boolean existsByOrganizationIdAndStatusAndCreatedAtAfter(
            UUID organizationId, String status, Instant after);

    boolean existsByOrganizationIdAndStatusAndExpiresAtAfter(
            UUID organizationId, String status, Instant after);

    List<TenantExport> findByStatusAndExpiresAtBefore(String status, Instant before);
}
