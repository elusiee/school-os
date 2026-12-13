package com.empuci.school_mgt_system.modules.careers.onboarding.repository;

import com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingHandoffItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerOnboardingHandoffItemRepository extends JpaRepository<CareerOnboardingHandoffItem, UUID> {
    List<CareerOnboardingHandoffItem> findByHandoffIdOrderByCategoryIdAscSortOrderAsc(UUID handoffId);
    Optional<CareerOnboardingHandoffItem> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
