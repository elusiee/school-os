package com.empuci.school_mgt_system.modules.careers.onboarding.repository;

import com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingEvidence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerOnboardingEvidenceRepository extends JpaRepository<CareerOnboardingEvidence, UUID> {
    List<CareerOnboardingEvidence> findByHandoffIdOrderByUploadedAtDesc(UUID handoffId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from CareerOnboardingEvidence e where e.id = :id")
    Optional<CareerOnboardingEvidence> findByIdForUpdate(@Param("id") UUID id);
}
