package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.GateDismissalPolicyClass;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GateDismissalPolicyClassRepository extends JpaRepository<GateDismissalPolicyClass, UUID> {
    List<GateDismissalPolicyClass> findAllByGateConfigurationId(UUID gateConfigurationId);
}
