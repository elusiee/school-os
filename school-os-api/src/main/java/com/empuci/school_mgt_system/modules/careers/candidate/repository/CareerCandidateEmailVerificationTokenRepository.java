package com.empuci.school_mgt_system.modules.careers.candidate.repository;

import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateEmailVerificationToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerCandidateEmailVerificationTokenRepository extends JpaRepository<CareerCandidateEmailVerificationToken, UUID> {
    Optional<CareerCandidateEmailVerificationToken> findByTokenHashAndConsumedAtIsNull(String tokenHash);
    List<CareerCandidateEmailVerificationToken> findByCandidateIdAndConsumedAtIsNull(UUID candidateId);
}
