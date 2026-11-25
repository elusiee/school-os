package com.empuci.school_mgt_system.modules.academic.repository;

import com.empuci.school_mgt_system.common.repository.BranchScopedRepository;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ClassSectionRepository extends BranchScopedRepository<ClassSection, UUID> {
    java.util.List<ClassSection> findByBranchId(UUID branchId);
    java.util.Optional<ClassSection> findByIdAndBranchId(UUID id, UUID branchId);
    java.util.List<ClassSection> findByClassTeacherId(UUID classTeacherId);
    java.util.List<ClassSection> findByClassesId(UUID classId);
    java.util.Optional<ClassSection> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
