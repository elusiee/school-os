package com.empuci.school_mgt_system.modules.organization.repository;

import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

    // Derived finder method to query an organization by its unique URL slug if needed
    Optional<Organization> findBySlug(String slug);

    // Derived finder method to query an organization by its ID
    Optional<Organization> findById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Organization o WHERE o.id = :id")
    Optional<Organization> findByIdWithLock(@Param("id") UUID id);

}
