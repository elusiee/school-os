package com.empuci.school_mgt_system.modules.legal.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.legal.dto.LegalDtos.*;
import com.empuci.school_mgt_system.modules.legal.entity.LegalDocument;
import com.empuci.school_mgt_system.modules.legal.entity.LegalDocumentVersion;
import com.empuci.school_mgt_system.modules.legal.entity.LegalSetting;
import com.empuci.school_mgt_system.modules.legal.enums.AcceptanceScope;
import com.empuci.school_mgt_system.modules.legal.enums.VersionStatus;
import com.empuci.school_mgt_system.modules.legal.repository.LegalDocumentRepository;
import com.empuci.school_mgt_system.modules.legal.repository.LegalDocumentVersionRepository;
import com.empuci.school_mgt_system.modules.legal.repository.LegalSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Legal documents: drafting, publishing (immutable once live) and public reading.
 * Platform staff only ever reach the write methods through PLATFORM_LEGAL_* authorities.
 */
@Service
@RequiredArgsConstructor
public class LegalDocumentService {

    private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    private final LegalDocumentRepository documentRepository;
    private final LegalDocumentVersionRepository versionRepository;
    private final LegalSettingRepository settingRepository;

    // ------------------------------------------------------------------ public reads

    @Transactional(readOnly = true)
    public List<PublicDocumentSummary> listPublished() {
        List<LegalDocument> docs = documentRepository.findAllByPublicDocumentTrueOrderByTitleAsc();
        Map<UUID, LegalDocumentVersion> live = publishedByDocument(docs);
        return docs.stream()
                .filter(d -> live.containsKey(d.getId()))
                .map(d -> new PublicDocumentSummary(d.getDocKey(), d.getTitle(), d.getCategory(),
                        live.get(d.getId()).getVersionLabel(), live.get(d.getId()).getEffectiveDate(),
                        d.isRequiresAcceptance(), d.getAcceptanceScope()))
                .toList();
    }

    /** The live version, or a specific earlier published/retired version when versionLabel is given. */
    @Transactional(readOnly = true)
    public PublicDocument getPublished(String key, String versionLabel) {
        LegalDocument doc = documentRepository.findByDocKey(key == null ? "" : key.toUpperCase(Locale.ROOT))
                .filter(LegalDocument::isPublicDocument)
                .orElseThrow(() -> new ResourceNotFoundException("Document not found"));

        LegalDocumentVersion version = (versionLabel == null || versionLabel.isBlank())
                ? versionRepository.findByDocumentIdAndStatus(doc.getId(), VersionStatus.PUBLISHED).orElse(null)
                : versionRepository.findByDocumentIdAndVersionLabel(doc.getId(), versionLabel.trim())
                        .filter(v -> v.getStatus() != VersionStatus.DRAFT).orElse(null);
        if (version == null) {
            throw new ResourceNotFoundException("Document not found");
        }
        return new PublicDocument(doc.getDocKey(), doc.getTitle(), doc.getCategory(), version.getVersionLabel(),
                version.getEffectiveDate(), version.getPublishedAt(), version.getContentHash(),
                doc.isRequiresAcceptance(), doc.getAcceptanceScope(), "markdown", version.getRenderedContent());
    }

    // ------------------------------------------------------------------ platform: documents

    @Transactional(readOnly = true)
    public List<DocumentSummaryResponse> listDocuments() {
        List<LegalDocument> docs = documentRepository.findAllByOrderByTitleAsc();
        Map<UUID, LegalDocumentVersion> live = publishedByDocument(docs);
        return docs.stream().map(d -> new DocumentSummaryResponse(
                d.getId(), d.getDocKey(), d.getTitle(), d.getCategory(), d.getAcceptanceScope(),
                d.isRequiresAcceptance(), d.isPublicDocument(),
                live.containsKey(d.getId()) ? live.get(d.getId()).getVersionLabel() : null,
                versionRepository.findAllByDocumentIdOrderByCreatedAtDesc(d.getId()).stream()
                        .anyMatch(v -> v.getStatus() == VersionStatus.DRAFT),
                d.getUpdatedAt())).toList();
    }

    @Transactional(readOnly = true)
    public DocumentDetailResponse getDocument(UUID documentId) {
        LegalDocument d = load(documentId);
        return new DocumentDetailResponse(d.getId(), d.getDocKey(), d.getTitle(), d.getDescription(), d.getCategory(),
                d.getAcceptanceScope(), d.isRequiresAcceptance(), d.isPublicDocument(),
                versionRepository.findAllByDocumentIdOrderByCreatedAtDesc(d.getId()).stream()
                        .map(LegalDocumentService::toResponse).toList());
    }

    @Transactional
    public DocumentDetailResponse createDocument(UUID adminId, CreateDocumentRequest req) {
        String key = req.key().trim().toUpperCase(Locale.ROOT);
        if (documentRepository.existsByDocKey(key)) {
            throw new ConflictException("A document with the key " + key + " already exists");
        }
        if (req.requiresAcceptance() && req.acceptanceScope() == AcceptanceScope.NONE) {
            throw new IllegalArgumentException("A document that requires acceptance needs an acceptance scope (USER or ORGANIZATION)");
        }

        LegalDocument d = new LegalDocument();
        d.setDocKey(key);
        d.setTitle(req.title().trim());
        d.setDescription(req.description());
        d.setCategory(req.category().trim().toUpperCase(Locale.ROOT));
        d.setAcceptanceScope(req.acceptanceScope());
        d.setRequiresAcceptance(req.requiresAcceptance());
        d.setPublicDocument(req.publicDocument());
        d.setCreatedBy(adminId);
        d = documentRepository.save(d);

        if (req.content() != null && !req.content().isBlank()) {
            newDraft(d.getId(), "1.0", req.content(), "First draft", adminId);
        }
        return getDocument(d.getId());
    }

    @Transactional
    public VersionResponse createVersion(UUID adminId, UUID documentId, CreateVersionRequest req) {
        load(documentId);
        String label = req.versionLabel().trim();
        if (versionRepository.existsByDocumentIdAndVersionLabel(documentId, label)) {
            throw new ConflictException("Version " + label + " already exists for this document");
        }
        if (versionRepository.findAllByDocumentIdOrderByCreatedAtDesc(documentId).stream()
                .anyMatch(v -> v.getStatus() == VersionStatus.DRAFT)) {
            throw new ConflictException("This document already has a draft. Edit or publish it first.");
        }

        String content = req.content();
        if (content == null || content.isBlank()) {
            content = versionRepository.findAllByDocumentIdOrderByCreatedAtDesc(documentId).stream()
                    .findFirst().map(LegalDocumentVersion::getContent)
                    .orElseThrow(() -> new IllegalArgumentException("Content is required for the first version"));
        }
        return toResponse(newDraft(documentId, label, content, req.changeSummary(), adminId));
    }

    @Transactional
    public VersionResponse updateDraft(UUID versionId, UpdateVersionRequest req) {
        LegalDocumentVersion v = versionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("Version not found"));
        if (v.getStatus() != VersionStatus.DRAFT) {
            throw new ConflictException("Only a DRAFT can be edited. Create a new version to change a published document.");
        }
        if (req.versionLabel() != null && !req.versionLabel().isBlank()
                && !req.versionLabel().trim().equals(v.getVersionLabel())) {
            if (versionRepository.existsByDocumentIdAndVersionLabel(v.getDocumentId(), req.versionLabel().trim())) {
                throw new ConflictException("Version " + req.versionLabel().trim() + " already exists for this document");
            }
            v.setVersionLabel(req.versionLabel().trim());
        }
        if (req.content() != null && !req.content().isBlank()) v.setContent(req.content());
        if (req.changeSummary() != null) v.setChangeSummary(req.changeSummary());
        return toResponse(versionRepository.save(v));
    }

    /** Shows exactly what would be published today, and which placeholders are still missing. */
    @Transactional(readOnly = true)
    public PreviewResponse preview(UUID versionId) {
        LegalDocumentVersion v = versionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("Version not found"));
        PlaceholderRenderer.Result r = PlaceholderRenderer.render(v.getContent(), values(LocalDate.now()));
        return new PreviewResponse(r.text(), List.copyOf(r.unresolved()));
    }

    /**
     * Makes a draft live: fills the placeholders, freezes the text and its SHA-256, retires the previous live
     * version. Refuses while any placeholder is still unset, so template tokens can never go live.
     */
    @Transactional
    public VersionResponse publish(UUID adminId, UUID versionId, PublishRequest req) {
        LegalDocumentVersion v = versionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("Version not found"));
        if (v.getStatus() != VersionStatus.DRAFT) {
            throw new ConflictException("Only a DRAFT can be published");
        }

        LocalDate effective = req != null && req.effectiveDate() != null ? req.effectiveDate() : LocalDate.now();
        PlaceholderRenderer.Result rendered = PlaceholderRenderer.render(v.getContent(), values(effective));
        if (!rendered.unresolved().isEmpty()) {
            throw new ConflictException("Cannot publish: these legal settings are not set yet: "
                    + String.join(", ", rendered.unresolved()));
        }

        versionRepository.findByDocumentIdAndStatus(v.getDocumentId(), VersionStatus.PUBLISHED).ifPresent(old -> {
            old.setStatus(VersionStatus.RETIRED);
            versionRepository.saveAndFlush(old);
        });

        v.setRenderedContent(rendered.text());
        v.setContentHash(PlaceholderRenderer.sha256(rendered.text()));
        v.setEffectiveDate(effective);
        v.setPublishedAt(Instant.now());
        v.setPublishedBy(adminId);
        v.setStatus(VersionStatus.PUBLISHED);
        return toResponse(versionRepository.saveAndFlush(v));
    }

    // ------------------------------------------------------------------ platform: settings

    @Transactional(readOnly = true)
    public List<SettingResponse> settings() {
        return settingRepository.findAllByOrderBySettingKeyAsc().stream()
                .map(s -> new SettingResponse(s.getSettingKey(), s.getSettingValue(), s.getDescription(),
                        s.getSettingValue() != null, s.getUpdatedAt()))
                .toList();
    }

    @Transactional
    public SettingResponse updateSetting(UUID adminId, String key, String value) {
        if (key == null || !key.matches("^[a-z][a-z0-9_]{1,59}$")) {
            throw new IllegalArgumentException("Setting keys are lower_snake_case, 2-60 characters");
        }
        if ("effective_date".equals(key)) {
            throw new IllegalArgumentException("effective_date is set when a version is published");
        }
        LegalSetting s = settingRepository.findById(key).orElseGet(() -> {
            LegalSetting n = new LegalSetting();
            n.setSettingKey(key);
            return n;
        });
        s.setSettingValue(value);
        s.setUpdatedBy(adminId);
        s = settingRepository.save(s);
        return new SettingResponse(s.getSettingKey(), s.getSettingValue(), s.getDescription(),
                s.getSettingValue() != null, s.getUpdatedAt());
    }

    // ------------------------------------------------------------------ internals

    private LegalDocument load(UUID id) {
        return documentRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Document not found"));
    }

    private LegalDocumentVersion newDraft(UUID documentId, String label, String content, String summary, UUID adminId) {
        LegalDocumentVersion v = new LegalDocumentVersion();
        v.setDocumentId(documentId);
        v.setVersionLabel(label);
        v.setContent(content);
        v.setChangeSummary(summary);
        v.setStatus(VersionStatus.DRAFT);
        v.setCreatedBy(adminId);
        return versionRepository.save(v);
    }

    private Map<UUID, LegalDocumentVersion> publishedByDocument(List<LegalDocument> docs) {
        if (docs.isEmpty()) return Map.of();
        return versionRepository.findAllByDocumentIdInAndStatus(
                        docs.stream().map(LegalDocument::getId).toList(), VersionStatus.PUBLISHED).stream()
                .collect(Collectors.toMap(LegalDocumentVersion::getDocumentId, v -> v, (a, b) -> a));
    }

    private Map<String, String> values(LocalDate effectiveDate) {
        Map<String, String> map = new HashMap<>();
        for (LegalSetting s : settingRepository.findAll()) {
            if (s.getSettingValue() != null) map.put(s.getSettingKey(), s.getSettingValue());
        }
        map.put("effective_date", LONG_DATE.format(effectiveDate));
        return map;
    }

    private static VersionResponse toResponse(LegalDocumentVersion v) {
        return new VersionResponse(v.getId(), v.getVersionLabel(), v.getStatus(), v.getContent(),
                v.getRenderedContent(), v.getContentHash(), v.getChangeSummary(), v.getEffectiveDate(),
                v.getPublishedAt(), v.getCreatedAt(), v.getUpdatedAt());
    }
}
