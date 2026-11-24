package com.empuci.school_mgt_system.modules.media.repository;

import com.empuci.school_mgt_system.modules.media.entity.Asset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AssetRepository extends JpaRepository<Asset, UUID> {

    /** The ONLY way the API loads an asset: the organization is part of the lookup. */
    Optional<Asset> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Query("SELECT COALESCE(SUM(a.sizeBytes), 0) FROM Asset a WHERE a.organizationId = :organizationId")
    long totalBytesForOrganization(@Param("organizationId") UUID organizationId);
}
