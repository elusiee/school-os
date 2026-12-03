package com.empuci.school_mgt_system.modules.reportcarddesigner.repository;
import com.empuci.school_mgt_system.modules.reportcarddesigner.entity.RcTemplateAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface RcTemplateAssignmentRepository extends JpaRepository<RcTemplateAssignment, UUID> {
    List<RcTemplateAssignment> findByOrganizationIdAndActiveTrue(UUID organizationId);
    Optional<RcTemplateAssignment> findByIdAndOrganizationId(UUID id, UUID organizationId);
    Optional<RcTemplateAssignment> findByOrganizationIdAndScopeTypeAndActiveTrue(UUID organizationId, String scopeType);
    Optional<RcTemplateAssignment> findByOrganizationIdAndBranchIdAndScopeTypeAndActiveTrue(UUID organizationId, UUID branchId, String scopeType);
    Optional<RcTemplateAssignment> findByOrganizationIdAndClassIdAndScopeTypeAndActiveTrue(UUID organizationId, UUID classId, String scopeType);
    Optional<RcTemplateAssignment> findByOrganizationIdAndClassSectionIdAndScopeTypeAndActiveTrue(UUID organizationId, UUID classSectionId, String scopeType);
}
