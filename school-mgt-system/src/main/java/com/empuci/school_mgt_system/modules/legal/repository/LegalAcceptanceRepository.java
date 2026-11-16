package com.empuci.school_mgt_system.modules.legal.repository;

import com.empuci.school_mgt_system.modules.legal.entity.LegalAcceptance;
import com.empuci.school_mgt_system.modules.legal.enums.AcceptanceScope;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LegalAcceptanceRepository extends JpaRepository<LegalAcceptance, UUID> {

    Optional<LegalAcceptance> findByVersionIdAndUserIdAndScope(UUID versionId, UUID userId, AcceptanceScope scope);

    Optional<LegalAcceptance> findByVersionIdAndOrganizationIdAndScope(UUID versionId, UUID organizationId, AcceptanceScope scope);

    List<LegalAcceptance> findAllByUserIdAndScopeAndVersionIdIn(UUID userId, AcceptanceScope scope, Collection<UUID> versionIds);

    List<LegalAcceptance> findAllByOrganizationIdAndScopeAndVersionIdIn(UUID organizationId, AcceptanceScope scope, Collection<UUID> versionIds);

    Page<LegalAcceptance> findAllByOrganizationIdOrderByAcceptedAtDesc(UUID organizationId, Pageable pageable);

    /** Platform view. The flags avoid nullable-parameter typing problems: no filter = flag false. */
    @Query("""
    SELECT a
    FROM LegalAcceptance a, LegalDocumentVersion v
    WHERE a.versionId = v.id
      AND (:filterOrg = FALSE OR a.organizationId = :organizationId)
      AND (:filterDoc = FALSE OR v.documentId = :documentId)
    ORDER BY a.acceptedAt DESC
    """)
    Page<LegalAcceptance> search(
            @Param("filterOrg") boolean filterOrg,
            @Param("organizationId") UUID organizationId,
            @Param("filterDoc") boolean filterDoc,
            @Param("documentId") UUID documentId,
            Pageable pageable);
}
