package com.empuci.school_mgt_system.modules.legal.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.legal.dto.LegalDtos.AcceptanceResponse;
import com.empuci.school_mgt_system.modules.legal.dto.LegalDtos.RequirementResponse;
import com.empuci.school_mgt_system.modules.legal.entity.LegalAcceptance;
import com.empuci.school_mgt_system.modules.legal.entity.LegalDocument;
import com.empuci.school_mgt_system.modules.legal.entity.LegalDocumentVersion;
import com.empuci.school_mgt_system.modules.legal.enums.AcceptanceScope;
import com.empuci.school_mgt_system.modules.legal.enums.VersionStatus;
import com.empuci.school_mgt_system.modules.legal.repository.LegalAcceptanceRepository;
import com.empuci.school_mgt_system.modules.legal.repository.LegalDocumentRepository;
import com.empuci.school_mgt_system.modules.legal.repository.LegalDocumentVersionRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Click-wrap acceptance, kept as evidence (version, SHA-256 of the exact text, time, network address).
 * USER documents are accepted by each person; ORGANIZATION documents (Master Service Agreement, Data
 * Processing Agreement) are accepted once for the school, by someone holding LEGAL_ACCEPT.
 * The school always comes from the signed-in session.
 */
@Service
@RequiredArgsConstructor
public class LegalAcceptanceService {

    public static final String PERM_ACCEPT = "LEGAL_ACCEPT";

    private final LegalDocumentRepository documentRepository;
    private final LegalDocumentVersionRepository versionRepository;
    private final LegalAcceptanceRepository acceptanceRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityHelper;

    /** What this user (and school) still has to accept, and what is already accepted. */
    @Transactional(readOnly = true)
    public List<RequirementResponse> requirements() {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        List<LegalDocument> docs = documentRepository.findAllByRequiresAcceptanceTrueOrderByTitleAsc();
        if (docs.isEmpty()) return List.of();

        Map<UUID, LegalDocumentVersion> live = versionRepository
                .findAllByDocumentIdInAndStatus(docs.stream().map(LegalDocument::getId).toList(), VersionStatus.PUBLISHED)
                .stream().collect(Collectors.toMap(LegalDocumentVersion::getDocumentId, Function.identity(), (a, b) -> a));
        List<UUID> versionIds = live.values().stream().map(LegalDocumentVersion::getId).toList();

        Map<UUID, LegalAcceptance> byUser = acceptanceRepository
                .findAllByUserIdAndScopeAndVersionIdIn(user.userId(), AcceptanceScope.USER, versionIds).stream()
                .collect(Collectors.toMap(LegalAcceptance::getVersionId, Function.identity(), (a, b) -> a));
        Map<UUID, LegalAcceptance> byOrg = acceptanceRepository
                .findAllByOrganizationIdAndScopeAndVersionIdIn(user.organizationId(), AcceptanceScope.ORGANIZATION, versionIds).stream()
                .collect(Collectors.toMap(LegalAcceptance::getVersionId, Function.identity(), (a, b) -> a));
        boolean canAcceptForSchool = canAcceptForSchool(user);

        List<RequirementResponse> result = new ArrayList<>();
        for (LegalDocument d : docs) {
            LegalDocumentVersion v = live.get(d.getId());
            if (v == null) continue;                                   // nothing published yet: nothing to accept
            LegalAcceptance done = d.getAcceptanceScope() == AcceptanceScope.USER
                    ? byUser.get(v.getId()) : byOrg.get(v.getId());
            result.add(new RequirementResponse(d.getDocKey(), d.getTitle(), v.getId(), v.getVersionLabel(),
                    v.getEffectiveDate(), d.getAcceptanceScope(), done != null,
                    done == null ? null : done.getAcceptedAt(),
                    d.getAcceptanceScope() == AcceptanceScope.USER || canAcceptForSchool, v.getContentHash()));
        }
        return result;
    }

    @Transactional
    public AcceptanceResponse accept(UUID versionId, String ipAddress, String userAgent) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();

        LegalDocumentVersion version = versionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("Document version not found"));
        if (version.getStatus() != VersionStatus.PUBLISHED) {
            throw new ConflictException("That version is no longer current. Reload the document and accept the latest version.");
        }
        LegalDocument doc = documentRepository.findById(version.getDocumentId())
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        if (!doc.isRequiresAcceptance() || doc.getAcceptanceScope() == AcceptanceScope.NONE) {
            throw new IllegalArgumentException("This document does not need to be accepted");
        }

        AcceptanceScope scope = doc.getAcceptanceScope();
        if (scope == AcceptanceScope.ORGANIZATION && !canAcceptForSchool(user)) {
            throw new AccessDeniedException("Only a school owner or administrator can accept this agreement for the school");
        }

        Optional<LegalAcceptance> existing = find(version.getId(), user, scope);
        if (existing.isPresent()) {
            return toResponse(existing.get(), doc, version);          // accepting twice is harmless
        }

        LegalAcceptance a = new LegalAcceptance();
        a.setVersionId(version.getId());
        a.setOrganizationId(user.organizationId());
        a.setUserId(user.userId());
        a.setScope(scope);
        a.setContentHash(version.getContentHash());
        a.setIpAddress(truncate(ipAddress, 64));
        a.setUserAgent(truncate(userAgent, 300));
        try {
            return toResponse(acceptanceRepository.saveAndFlush(a), doc, version);
        } catch (DataIntegrityViolationException raced) {
            return toResponse(find(version.getId(), user, scope).orElseThrow(() -> raced), doc, version);
        }
    }

    /** The school's acceptance history (needs LEGAL_VIEW). */
    @Transactional(readOnly = true)
    public Page<AcceptanceResponse> history(Pageable pageable) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        return toResponses(acceptanceRepository.findAllByOrganizationIdOrderByAcceptedAtDesc(user.organizationId(), pageable));
    }

    /** Platform view across schools. */
    @Transactional(readOnly = true)
    public Page<AcceptanceResponse> search(UUID organizationId, String documentKey, Pageable pageable) {
        UUID documentId = null;
        if (documentKey != null && !documentKey.isBlank()) {
            documentId = documentRepository.findByDocKey(documentKey.trim().toUpperCase(Locale.ROOT))
                    .map(LegalDocument::getId).orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        }
        UUID none = new UUID(0, 0);
        return toResponses(acceptanceRepository.search(organizationId != null,
                organizationId == null ? none : organizationId, documentId != null,
                documentId == null ? none : documentId, pageable));
    }

    // ------------------------------------------------------------------

    private Page<AcceptanceResponse> toResponses(Page<LegalAcceptance> page) {
        Map<UUID, LegalDocumentVersion> versions = versionRepository
                .findAllById(page.getContent().stream().map(LegalAcceptance::getVersionId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(LegalDocumentVersion::getId, Function.identity()));
        Map<UUID, LegalDocument> docs = documentRepository
                .findAllById(versions.values().stream().map(LegalDocumentVersion::getDocumentId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(LegalDocument::getId, Function.identity()));
        Map<UUID, String> orgNames = organizationRepository
                .findAllById(page.getContent().stream().map(LegalAcceptance::getOrganizationId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Organization::getId, Organization::getName));
        Map<UUID, String> emails = userRepository
                .findAllById(page.getContent().stream().map(LegalAcceptance::getUserId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(User::getId, User::getEmail));

        return page.map(a -> {
            LegalDocumentVersion v = versions.get(a.getVersionId());
            LegalDocument d = v == null ? null : docs.get(v.getDocumentId());
            return new AcceptanceResponse(a.getId(), d == null ? null : d.getDocKey(), d == null ? null : d.getTitle(),
                    a.getVersionId(), v == null ? null : v.getVersionLabel(), a.getScope(), a.getOrganizationId(),
                    orgNames.get(a.getOrganizationId()), a.getUserId(), emails.get(a.getUserId()),
                    a.getContentHash(), a.getIpAddress(), a.getAcceptedAt());
        });
    }

    private AcceptanceResponse toResponse(LegalAcceptance a, LegalDocument d, LegalDocumentVersion v) {
        return new AcceptanceResponse(a.getId(), d.getDocKey(), d.getTitle(), v.getId(), v.getVersionLabel(),
                a.getScope(), a.getOrganizationId(), null, a.getUserId(), null, a.getContentHash(),
                a.getIpAddress(), a.getAcceptedAt());
    }

    private Optional<LegalAcceptance> find(UUID versionId, AuthenticatedUser user, AcceptanceScope scope) {
        return scope == AcceptanceScope.USER
                ? acceptanceRepository.findByVersionIdAndUserIdAndScope(versionId, user.userId(), scope)
                : acceptanceRepository.findByVersionIdAndOrganizationIdAndScope(versionId, user.organizationId(), scope);
    }

    private boolean canAcceptForSchool(AuthenticatedUser user) {
        return authorizationService.hasOrganizationPermission(
                user.userId(), user.organizationId(), BranchContext.getBranchId(), PERM_ACCEPT);
    }

    private static String truncate(String s, int max) {
        return s == null ? null : (s.length() <= max ? s : s.substring(0, max));
    }
}
