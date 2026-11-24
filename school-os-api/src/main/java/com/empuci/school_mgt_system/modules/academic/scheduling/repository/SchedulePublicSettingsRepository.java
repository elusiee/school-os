package com.empuci.school_mgt_system.modules.academic.scheduling.repository;

import com.empuci.school_mgt_system.modules.academic.scheduling.entity.SchedulePublicSettings;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


import java.util.Optional;
import java.util.UUID;

public interface SchedulePublicSettingsRepository extends JpaRepository<SchedulePublicSettings, UUID> {
    @Query("SELECT s FROM SchedulePublicSettings s WHERE s.organization.id = :organizationId AND s.branch.id = :branchId")
    Optional<SchedulePublicSettings> findByOrganizationIdAndBranchId(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId
    );

    Optional<SchedulePublicSettings> findByBranchId(UUID branchId);
}
