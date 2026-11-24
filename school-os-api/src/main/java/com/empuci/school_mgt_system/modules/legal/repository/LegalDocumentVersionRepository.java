package com.empuci.school_mgt_system.modules.legal.repository;

import com.empuci.school_mgt_system.modules.legal.entity.LegalDocumentVersion;
import com.empuci.school_mgt_system.modules.legal.enums.VersionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LegalDocumentVersionRepository extends JpaRepository<LegalDocumentVersion, UUID> {

    List<LegalDocumentVersion> findAllByDocumentIdOrderByCreatedAtDesc(UUID documentId);

    Optional<LegalDocumentVersion> findByDocumentIdAndStatus(UUID documentId, VersionStatus status);

    Optional<LegalDocumentVersion> findByDocumentIdAndVersionLabel(UUID documentId, String versionLabel);

    boolean existsByDocumentIdAndVersionLabel(UUID documentId, String versionLabel);

    List<LegalDocumentVersion> findAllByDocumentIdInAndStatus(Collection<UUID> documentIds, VersionStatus status);
}
