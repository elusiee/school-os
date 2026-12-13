package com.empuci.school_mgt_system.modules.careers.application.repository;

import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplicationDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareerApplicationDocumentRepository extends JpaRepository<CareerApplicationDocument, UUID> {
    List<CareerApplicationDocument> findByApplicationIdOrderByUploadedAtAsc(UUID applicationId);
    Optional<CareerApplicationDocument> findByIdAndApplicationId(UUID id, UUID applicationId);
    Optional<CareerApplicationDocument> findByIdAndCandidateId(UUID id, UUID candidateId);
}
