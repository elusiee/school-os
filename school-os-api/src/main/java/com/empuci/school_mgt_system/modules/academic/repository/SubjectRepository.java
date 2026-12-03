package com.empuci.school_mgt_system.modules.academic.repository;

import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface SubjectRepository extends JpaRepository<Subject, UUID> {
    java.util.List<Subject> findByOrganizationId(UUID organizationId);
    java.util.Optional<Subject> findByIdAndOrganizationId(UUID id, UUID organizationId);
    boolean existsByOrganizationIdAndCode(UUID organizationId, String code);

    @Query("select count(s) from Subject s where s.organization.id = :organizationId and s.isActive = true")
    long countActiveByOrganizationId(@Param("organizationId") UUID organizationId);
}
