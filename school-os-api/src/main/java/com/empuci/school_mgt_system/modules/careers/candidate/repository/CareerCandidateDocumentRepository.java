package com.empuci.school_mgt_system.modules.careers.candidate.repository;

import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerCandidateDocumentRepository extends JpaRepository<CareerCandidateDocument, UUID> {
    List<CareerCandidateDocument> findByCandidateIdOrderByUploadedAtDesc(UUID candidateId);

    Optional<CareerCandidateDocument> findByIdAndCandidateId(UUID id, UUID candidateId);
}
