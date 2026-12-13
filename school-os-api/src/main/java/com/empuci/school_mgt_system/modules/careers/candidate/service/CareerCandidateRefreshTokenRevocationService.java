package com.empuci.school_mgt_system.modules.careers.candidate.service;

import com.empuci.school_mgt_system.modules.careers.candidate.repository.CareerCandidateRefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CareerCandidateRefreshTokenRevocationService {

    private final CareerCandidateRefreshTokenRepository refreshTokenRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeFamily(UUID family) {
        if (family == null) return;
        refreshTokenRepository.revokeFamily(family, Instant.now());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeAllForCandidate(UUID candidateId) {
        if (candidateId == null) return;
        refreshTokenRepository.revokeAllForCandidate(candidateId, Instant.now());
    }
}
