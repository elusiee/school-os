package com.empuci.school_mgt_system.modules.gate.repository;

import com.empuci.school_mgt_system.modules.gate.entity.GatePolicyRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface GatePolicyRuleRepository extends JpaRepository<GatePolicyRule, UUID> {
    @Query("""
        select r from GatePolicyRule r
        where r.organization.id = :organizationId
          and (r.scope = com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleScope.WHOLE_SCHOOL
               or r.branch.id = :branchId)
          and r.status = com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleStatus.ACTIVE
        """)
    List<GatePolicyRule> findActiveForScope(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId);

    @Query("""
        select r from GatePolicyRule r
        where r.organization.id = :organizationId
          and r.parentUser.id = :parentUserId
          and r.authoritySource = com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleAuthority.PARENT
          and r.category = com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleCategory.PICKUP_REQUIREMENT
          and r.status = com.empuci.school_mgt_system.modules.gate.enums.GatePolicyRuleStatus.ACTIVE
        order by r.createdAt desc
        """)
    List<GatePolicyRule> findActiveParentPickupPreferences(
            @Param("organizationId") UUID organizationId,
            @Param("parentUserId") UUID parentUserId);
}
