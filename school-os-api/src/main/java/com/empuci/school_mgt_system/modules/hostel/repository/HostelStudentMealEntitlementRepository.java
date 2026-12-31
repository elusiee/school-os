package com.empuci.school_mgt_system.modules.hostel.repository;

import com.empuci.school_mgt_system.modules.hostel.entity.HostelStudentMealEntitlement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface HostelStudentMealEntitlementRepository extends JpaRepository<HostelStudentMealEntitlement, UUID> {
    List<HostelStudentMealEntitlement> findByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEffectiveFromDesc(
            UUID organizationId, UUID branchId, UUID studentProfileId);

    @Query("""
        SELECT COUNT(e) > 0 FROM HostelStudentMealEntitlement e
        JOIN HostelMealPlanItem i ON i.mealPlanId = e.mealPlanId
        WHERE e.organizationId = :organizationId
          AND e.branchId = :branchId
          AND e.studentProfileId = :studentId
          AND i.mealTypeId = :mealTypeId
          AND e.active = true
          AND e.effectiveFrom <= :serviceDate
          AND (e.effectiveTo IS NULL OR e.effectiveTo >= :serviceDate)
        """)
    boolean isStudentEntitledOnDate(
            @Param("organizationId") UUID organizationId,
            @Param("branchId") UUID branchId,
            @Param("studentId") UUID studentId,
            @Param("mealTypeId") UUID mealTypeId,
            @Param("serviceDate") LocalDate serviceDate
    );
}
