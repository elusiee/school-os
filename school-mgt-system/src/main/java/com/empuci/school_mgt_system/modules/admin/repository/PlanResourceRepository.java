package com.empuci.school_mgt_system.modules.admin.repository;

import com.empuci.school_mgt_system.modules.admin.entity.PlanResource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlanResourceRepository extends JpaRepository<PlanResource, UUID> {
    Optional<PlanResource> findByCode(String code);
    List<PlanResource> findByIsActiveTrueOrderByCodeAsc();
}
