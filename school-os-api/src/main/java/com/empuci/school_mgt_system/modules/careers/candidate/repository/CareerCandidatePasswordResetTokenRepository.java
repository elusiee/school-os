package com.empuci.school_mgt_system.modules.careers.candidate.repository;

import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidatePasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerCandidatePasswordResetTokenRepository extends JpaRepository<CareerCandidatePasswordResetToken, UUID> {
    Optional<CareerCandidatePasswordResetToken> findByTokenHashAndConsumedAtIsNull(String tokenHash);
    List<CareerCandidatePasswordResetToken> findByCandidateIdAndConsumedAtIsNull(UUID candidateId);
}
