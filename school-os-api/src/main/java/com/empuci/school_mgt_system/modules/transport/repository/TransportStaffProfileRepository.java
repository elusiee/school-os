package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportStaffProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportStaffProfileRepository extends JpaRepository<TransportStaffProfile, UUID> {
    List<TransportStaffProfile> findByOrganizationIdAndHomeBranchIdOrderByCreatedAtDesc(UUID organizationId, UUID homeBranchId);
    List<TransportStaffProfile> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
    Optional<TransportStaffProfile> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<TransportStaffProfile> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);
    boolean existsByOrganizationIdAndUserId(UUID organizationId, UUID userId);
}
