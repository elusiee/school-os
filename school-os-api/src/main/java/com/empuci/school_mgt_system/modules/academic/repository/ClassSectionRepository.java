package com.empuci.school_mgt_system.modules.academic.repository;

import com.empuci.school_mgt_system.common.repository.BranchScopedRepository;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ClassSectionRepository extends BranchScopedRepository<ClassSection, UUID> {
    java.util.List<ClassSection> findByBranchId(UUID branchId);
    java.util.Optional<ClassSection> findByIdAndBranchId(UUID id, UUID branchId);
    java.util.List<ClassSection> findByClassTeacherId(UUID classTeacherId);
    java.util.List<ClassSection> findByClassesId(UUID classId);

    // ClassSection maps organization as an association and implements
    // TenantScoped.getOrganizationId(). Spring Data therefore resolves the
    // derived name "findByIdAndOrganizationId" to the bean property
    // "organizationId" and emits invalid JPQL (c.organizationId). Navigate the
    // association explicitly instead, as the other association-mapped entities
    // in this codebase do.
    @Query("select c from ClassSection c where c.id = :id and c.organization.id = :organizationId")
    java.util.Optional<ClassSection> findByIdAndOrganizationId(
            @Param("id") UUID id, @Param("organizationId") UUID organizationId);

    @Query("select count(c) from ClassSection c where c.organization.id = :organizationId and c.isActive = true")
    long countActiveByOrganizationId(@Param("organizationId") UUID organizationId);
}
