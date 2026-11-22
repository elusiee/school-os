package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.PlanResourceAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlanResourceAssignmentRepository extends JpaRepository<PlanResourceAssignment, UUID> {
    List<PlanResourceAssignment> findByPlan_IdOrderByResource_CodeAsc(UUID planId);

    Optional<PlanResourceAssignment> findByPlan_IdAndResource_Code(UUID planId, String resourceCode);

    void deleteByPlan_IdAndResource_Code(UUID planId, String resourceCode);
}
