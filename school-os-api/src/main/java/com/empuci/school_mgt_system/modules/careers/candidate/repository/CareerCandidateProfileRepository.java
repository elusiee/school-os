package com.empuci.school_mgt_system.modules.careers.candidate.repository;

import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CareerCandidateProfileRepository extends JpaRepository<CareerCandidateProfile, UUID> {
    Optional<CareerCandidateProfile> findByCandidateId(UUID candidateId);
}
