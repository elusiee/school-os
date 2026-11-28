package com.empuci.school_mgt_system.modules.finance.repository;

import com.empuci.school_mgt_system.modules.finance.entity.SchoolPaymentSettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SchoolPaymentSettingsRepository extends JpaRepository<SchoolPaymentSettings, UUID> {
    Optional<SchoolPaymentSettings> findByOrganizationId(UUID organizationId);
}
