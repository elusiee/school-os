package com.empuci.school_mgt_system.modules.careers.candidate.repository;

import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CareerCandidateAccountRepository extends JpaRepository<CareerCandidateAccount, UUID> {
    Optional<CareerCandidateAccount> findByEmailNormalized(String emailNormalized);
    boolean existsByEmailNormalized(String emailNormalized);
}
