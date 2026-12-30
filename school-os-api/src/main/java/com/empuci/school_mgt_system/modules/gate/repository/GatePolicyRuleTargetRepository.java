package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRuleTarget;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GatePolicyRuleTargetRepository extends JpaRepository<GatePolicyRuleTarget, UUID> {
    List<GatePolicyRuleTarget> findAllByOrganizationIdAndRule_Id(UUID organizationId, UUID ruleId);
}
