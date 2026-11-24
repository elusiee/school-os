package com.empuci.school_mgt_system.modules.media.repository;

import com.empuci.school_mgt_system.modules.media.entity.OrganizationBranding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrganizationBrandingRepository extends JpaRepository<OrganizationBranding, UUID> {
}
