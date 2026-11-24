package com.empuci.school_mgt_system.modules.academic.repository;

import com.empuci.school_mgt_system.common.repository.GlobalTenantRepository;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;

import java.util.UUID;

public interface ClassesRepository extends GlobalTenantRepository<Classes, UUID> {
    java.util.List<Classes> findByOrganizationIdOrderBySequenceAsc(UUID organizationId);
    java.util.Optional<Classes> findByIdAndOrganizationId(UUID id, UUID organizationId);
}