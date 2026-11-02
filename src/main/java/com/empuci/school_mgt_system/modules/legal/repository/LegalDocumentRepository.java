package com.empuci.school_mgt_system.modules.legal.repository;

import com.empuci.school_mgt_system.modules.legal.entity.LegalDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LegalDocumentRepository extends JpaRepository<LegalDocument, UUID> {

    Optional<LegalDocument> findByDocKey(String docKey);

    boolean existsByDocKey(String docKey);

    List<LegalDocument> findAllByOrderByTitleAsc();

    List<LegalDocument> findAllByPublicDocumentTrueOrderByTitleAsc();

    List<LegalDocument> findAllByRequiresAcceptanceTrueOrderByTitleAsc();
}
