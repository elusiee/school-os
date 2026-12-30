package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRuleHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface GatePolicyRuleHistoryRepository extends JpaRepository<GatePolicyRuleHistory, UUID> {
}
