package com.empuci.school_mgt_system.modules.transport.repository;

import com.empuci.school_mgt_system.modules.transport.entity.TransportStaffCredential;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransportStaffCredentialRepository extends JpaRepository<TransportStaffCredential, UUID> {
    List<TransportStaffCredential> findByOrganizationIdAndStaffProfileIdOrderByExpiryDateAsc(UUID organizationId, UUID staffProfileId);
    Optional<TransportStaffCredential> findByIdAndOrganizationIdAndStaffProfileId(UUID id, UUID organizationId, UUID staffProfileId);
}
