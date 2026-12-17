package com.empuci.school_mgt_system.modules.careers.onboarding.repository;

import com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingHandoff;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerOnboardingHandoffRepository extends JpaRepository<CareerOnboardingHandoff, UUID> {
    Optional<CareerOnboardingHandoff> findByOfferId(UUID offerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from CareerOnboardingHandoff h where h.offer.id = :offerId")
    Optional<CareerOnboardingHandoff> findByOfferIdForUpdate(@Param("offerId") UUID offerId);

    List<CareerOnboardingHandoff> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    List<CareerOnboardingHandoff> findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(UUID organizationId, UUID branchId);

    Optional<CareerOnboardingHandoff> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
