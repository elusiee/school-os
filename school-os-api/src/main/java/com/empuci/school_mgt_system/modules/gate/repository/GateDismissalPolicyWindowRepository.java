package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.GateDismissalPolicyWindow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GateDismissalPolicyWindowRepository extends JpaRepository<GateDismissalPolicyWindow, UUID> {
    List<GateDismissalPolicyWindow> findAllByGateConfigurationIdOrderByDayOfWeekAscStartTimeAsc(UUID gateConfigurationId);
}
