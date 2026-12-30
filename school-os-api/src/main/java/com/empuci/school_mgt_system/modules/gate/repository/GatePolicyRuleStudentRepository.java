package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRuleStudent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GatePolicyRuleStudentRepository extends JpaRepository<GatePolicyRuleStudent, UUID> {
    List<GatePolicyRuleStudent> findAllByOrganizationIdAndRule_Id(UUID organizationId, UUID ruleId);

    List<GatePolicyRuleStudent> findAllByOrganizationIdAndRule_IdIn(
            UUID organizationId,
            List<UUID> ruleIds);
}
