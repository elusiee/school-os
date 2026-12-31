package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.BoardingCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BoardingCategoryRepository extends JpaRepository<BoardingCategory, UUID> {
    @Query("""
        SELECT c FROM BoardingCategory c
        WHERE c.organizationId = :organizationId
          AND (c.branchId IS NULL OR c.branchId = :branchId)
        ORDER BY c.name ASC
        """)
    List<BoardingCategory> findAvailableForBranch(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId
    );

    Optional<BoardingCategory> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
