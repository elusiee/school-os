package com.empuci.school_mgt_system.modules.assignment.repository;

import com.empuci.school_mgt_system.modules.assignment.entity.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface AssignmentRepository extends JpaRepository<Assignment, UUID>, JpaSpecificationExecutor<Assignment> {
    Optional<Assignment> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
