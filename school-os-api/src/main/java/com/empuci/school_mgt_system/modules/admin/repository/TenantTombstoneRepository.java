package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.TenantTombstone;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TenantTombstoneRepository extends JpaRepository<TenantTombstone, UUID> {

    Optional<TenantTombstone> findFirstByOrganizationIdAndRestoredAtIsNull(UUID organizationId);

    Optional<TenantTombstone> findFirstBySlugIgnoreCaseAndRestoredAtIsNull(String slug);

    List<TenantTombstone> findByRestoredAtIsNullOrderByPurgedAtDesc();

    boolean existsBySlugIgnoreCaseAndRestoredAtIsNull(String slug);
}
