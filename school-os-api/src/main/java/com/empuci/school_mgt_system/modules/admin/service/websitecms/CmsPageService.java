package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageVersionDto;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPage;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPageMediaRef;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPageMediaRefId;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPageVersion;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsPageMediaRefRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsPageRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsPageVersionRepository;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.blocks.CmsBlockValidator;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CmsPageService {

    private final CmsPageRepository pageRepository;
    private final CmsPageVersionRepository versionRepository;
    private final CmsPageMediaRefRepository mediaRefRepository;
    private final CmsPublishedPageCache pageCache;
    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    private static final String PUBLISHED = "PUBLISHED";
    private static final String DRAFT = "DRAFT";

    private static final Set<String> MEDIA_KEY_NAMES = Set.of(
            "storageKey", "storage_key", "mediaKey", "media_key",
            "image", "src", "url", "file", "media"
    );

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsPageDto> listPages(AdminAuthenticatedUser principal) {
        return pageRepository.findAll().stream()
                .map(p -> toDto(p))
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public CmsPageDto getPage(String slug, AdminAuthenticatedUser principal) {
        CmsPage page = pageRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Page not found: " + slug));
        return toDto(page);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsPageDto createPage(CmsPageUpsertRequest req, AdminAuthenticatedUser principal) {
        if (!StringUtils.hasText(req.slug())) {
            throw new IllegalArgumentException("Slug is required");
        }
        if (pageRepository.existsById(req.slug())) {
            throw new ConflictException("A page with slug '" + req.slug() + "' already exists");
        }
        validateBlocks(req.blocks());

        CmsPage page = new CmsPage();
        page.setSlug(req.slug());
        page.setTitle(req.title());
        page.setStatus(DRAFT);
        page.setSeoTitle(req.seoTitle());
        page.setSeoMetaDescription(req.seoMetaDescription());
        page.setOgTitle(req.ogTitle());
        page.setOgDescription(req.ogDescription());
        page.setOgImage(req.ogImage());
        page.setCanonicalUrl(req.canonicalUrl());
        page.setIsIndexable(req.isIndexable() != null ? req.isIndexable() : true);
        page.setUpdatedBy(principal.adminId());
        page.setUpdatedAt(OffsetDateTime.now());
        pageRepository.saveAndFlush(page);

        CmsPageVersion version = new CmsPageVersion();
        version.setPageSlug(page.getSlug());
        version.setVersionNo(1);
        version.setBlocksJson(blocksJson(req.blocks()));
        version.setStatus(DRAFT);
        version.setCreatedBy(principal.adminId());
        versionRepository.saveAndFlush(version);

        page.setCurrentDraftVersionId(version.getId());
        pageRepository.saveAndFlush(page);

        syncMediaReferences(page.getSlug(), req.blocks());

        return toDto(page);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsPageDto updatePage(String slug, CmsPageUpsertRequest req, AdminAuthenticatedUser principal) {
        CmsPage page = pageRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Page not found: " + slug));
        if (req.blocks() != null) {
            validateBlocks(req.blocks());
        }

        if (req.title() != null) page.setTitle(req.title());
        if (req.seoTitle() != null) page.setSeoTitle(req.seoTitle());
        if (req.seoMetaDescription() != null) page.setSeoMetaDescription(req.seoMetaDescription());
        if (req.ogTitle() != null) page.setOgTitle(req.ogTitle());
        if (req.ogDescription() != null) page.setOgDescription(req.ogDescription());
        if (req.ogImage() != null) page.setOgImage(req.ogImage());
        if (req.canonicalUrl() != null) page.setCanonicalUrl(req.canonicalUrl());
        if (req.isIndexable() != null) page.setIsIndexable(req.isIndexable());
        page.setUpdatedBy(principal.adminId());
        page.setUpdatedAt(OffsetDateTime.now());
        pageRepository.saveAndFlush(page);

        if (req.blocks() != null) {
            Integer currentMax = versionRepository.maxVersionNo(slug);
            int nextNo = currentMax == null ? 1 : currentMax + 1;
            CmsPageVersion version = new CmsPageVersion();
            version.setPageSlug(slug);
            version.setVersionNo(nextNo);
            version.setBlocksJson(blocksJson(req.blocks()));
            version.setStatus(DRAFT);
            version.setCreatedBy(principal.adminId());
            versionRepository.saveAndFlush(version);

            page.setCurrentDraftVersionId(version.getId());
            pageRepository.saveAndFlush(page);

            syncMediaReferences(slug, req.blocks());
        }

        return toDto(page);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void publishPage(String slug, AdminAuthenticatedUser principal) {
        CmsPage page = pageRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Page not found: " + slug));

        CmsPageVersion draft = page.getCurrentDraftVersionId() != null
                ? versionRepository.findById(page.getCurrentDraftVersionId())
                    .orElseThrow(() -> new IllegalStateException("Draft version not found"))
                : null;
        if (draft == null || !DRAFT.equals(draft.getStatus())) {
            throw new IllegalStateException("No draft version to publish");
        }

        versionRepository.findByPageSlugAndStatus(slug, PUBLISHED).forEach(v -> {
            v.setStatus("ARCHIVED");
            versionRepository.save(v);
        });

        draft.setStatus(PUBLISHED);
        versionRepository.saveAndFlush(draft);

        page.setCurrentPublishedVersionId(draft.getId());
        page.setCurrentDraftVersionId(null);
        page.setStatus(PUBLISHED);
        page.setPublishedAt(OffsetDateTime.now());
        page.setUpdatedBy(principal.adminId());
        pageRepository.saveAndFlush(page);

        pageCache.evict(slug);

        log.info("Page {} published by {}", slug, principal.email());
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void unpublishPage(String slug, AdminAuthenticatedUser principal) {
        CmsPage page = pageRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Page not found: " + slug));

        if (page.getCurrentPublishedVersionId() != null) {
            CmsPageVersion published = versionRepository.findById(page.getCurrentPublishedVersionId())
                    .orElse(null);
            if (published != null) {
                published.setStatus("ARCHIVED");
                versionRepository.save(published);
            }
        }

        page.setCurrentPublishedVersionId(null);
        page.setStatus(DRAFT);
        page.setPublishedAt(null);
        page.setUpdatedBy(principal.adminId());
        pageRepository.saveAndFlush(page);

        pageCache.evict(slug);

        log.info("Page {} unpublished by {}", slug, principal.email());
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void archivePage(String slug, AdminAuthenticatedUser principal) {
        CmsPage page = pageRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Page not found: " + slug));
        mediaRefRepository.deleteByPageSlug(slug);
        pageRepository.archiveBySlug(slug);
        page.setUpdatedBy(principal.adminId());
        pageRepository.saveAndFlush(page);
        log.info("Page {} archived by {}", slug, principal.email());
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void unarchivePage(String slug, AdminAuthenticatedUser principal) {
        CmsPage page = pageRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Page not found: " + slug));
        if (!"ARCHIVED".equals(page.getStatus())) {
            throw new IllegalStateException("Only archived pages can be unarchived");
        }
        if (page.getCurrentPublishedVersionId() != null) {
            throw new IllegalStateException("Archived page has a published version; unpublish/restore explicitly");
        }
        page.setStatus(DRAFT);
        page.setUpdatedBy(principal.adminId());
        page.setUpdatedAt(OffsetDateTime.now());
        pageRepository.saveAndFlush(page);

        if (page.getCurrentDraftVersionId() != null) {
            syncMediaReferences(slug, readBlocks(page.getCurrentDraftVersionId()));
        }

        log.info("Page {} unarchived to draft by {}", slug, principal.email());
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsPageVersionDto> listVersions(String slug, AdminAuthenticatedUser principal) {
        return versionRepository.findByPageSlug(slug).stream()
                .map(this::toVersionDto)
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public CmsPageVersionDto getVersion(String slug, UUID versionId, AdminAuthenticatedUser principal) {
        CmsPageVersion version = versionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("Version not found: " + versionId));
        if (!slug.equals(version.getPageSlug())) {
            throw new IllegalArgumentException("Version does not belong to page " + slug);
        }
        return toVersionDto(version);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void restoreVersion(String slug, UUID versionId, AdminAuthenticatedUser principal) {
        CmsPageVersion version = versionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("Version not found: " + versionId));
        if (!slug.equals(version.getPageSlug())) {
            throw new IllegalArgumentException("Version does not belong to page " + slug);
        }

        CmsPage page = pageRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Page not found: " + slug));

        // Validate stored blocks before restoring (prevents propagating invalid content; legacy v1 accepted).
        JsonNode restoredBlocks = readBlocks(version.getId());
        validateBlocks(restoredBlocks);

        Integer currentMax = versionRepository.maxVersionNo(slug);
        int nextNo = currentMax == null ? 1 : currentMax + 1;
        CmsPageVersion restored = new CmsPageVersion();
        restored.setPageSlug(slug);
        restored.setVersionNo(nextNo);
        restored.setBlocksJson(version.getBlocksJson());
        restored.setStatus(DRAFT);
        restored.setCreatedBy(principal.adminId());
        versionRepository.saveAndFlush(restored);

        page.setCurrentDraftVersionId(restored.getId());
        page.setUpdatedBy(principal.adminId());
        page.setUpdatedAt(OffsetDateTime.now());
        pageRepository.saveAndFlush(page);

        syncMediaReferences(slug, readBlocks(version.getId()));

        log.info("Page {} restored version {} as new draft by {}", slug, versionId, principal.email());
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public CmsPageDto getPublishedPage(String slug) {
        CmsPage page = pageRepository.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Page not found: " + slug));
        if (page.getCurrentPublishedVersionId() == null) {
            throw new ResourceNotFoundException("Page is not published: " + slug);
        }
        return toDto(page);
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsPageDto> listPublishedPages() {
        return pageRepository.findPublishedPages().stream()
                .map(p -> toDto(p))
                .toList();
    }

    // ------------------------------------------------------------------
    // Media reference management
    // ------------------------------------------------------------------

    /**
     * Replaces all media references for a page based on the current blocks.
     * Called inside a transaction from create/update/restore.
     */
    private void syncMediaReferences(String pageSlug, JsonNode blocks) {
        mediaRefRepository.deleteByPageSlug(pageSlug);

        Set<String> mediaKeys = extractMediaKeys(blocks);
        if (mediaKeys.isEmpty()) {
            return;
        }

        List<CmsPageMediaRef> refs = new ArrayList<>();
        for (String key : mediaKeys) {
            CmsPageMediaRef ref = new CmsPageMediaRef();
            ref.setPageSlug(pageSlug);
            ref.setMediaStorageKey(key);
            refs.add(ref);
        }
        mediaRefRepository.saveAllAndFlush(refs);
    }

    /**
     * Recursively extracts media storage keys from a blocks JSON tree.
     * Looks for string values under common media key names.
     */
    private Set<String> extractMediaKeys(JsonNode node) {
        Set<String> keys = new TreeSet<>();
        if (node == null) {
            return keys;
        }
        extractMediaKeysRecursive(node, keys);
        return keys;
    }

    private void extractMediaKeysRecursive(JsonNode node, Set<String> keys) {
        if (node.isObject()) {
            for (var entry : node.properties()) {
                String fieldName = entry.getKey();
                JsonNode value = entry.getValue();
                if (MEDIA_KEY_NAMES.contains(fieldName) && value.isString()) {
                    String key = value.asString();
                    if (!key.isBlank()) {
                        keys.add(key);
                    }
                } else {
                    extractMediaKeysRecursive(value, keys);
                }
            }
        } else if (node.isArray()) {
            for (JsonNode element : node) {
                extractMediaKeysRecursive(element, keys);
            }
        }
    }

    // ------------------------------------------------------------------
    // Mapping
    // ------------------------------------------------------------------

    private CmsPageDto toDto(CmsPage page) {
        JsonNode publishedBlocks = readBlocks(page.getCurrentPublishedVersionId());
        JsonNode draftBlocks = readBlocks(page.getCurrentDraftVersionId());

        return new CmsPageDto(
                page.getSlug(),
                page.getTitle(),
                page.getStatus(),
                page.getSeoTitle(),
                page.getSeoMetaDescription(),
                page.getOgTitle(),
                page.getOgDescription(),
                page.getOgImage(),
                page.getCanonicalUrl(),
                page.getIsIndexable(),
                page.getCurrentPublishedVersionId(),
                page.getCurrentDraftVersionId(),
                page.getPublishedAt() != null ? page.getPublishedAt().toString() : null,
                page.getUpdatedAt() != null ? page.getUpdatedAt().toString() : null,
                page.getUpdatedBy(),
                publishedBlocks,
                draftBlocks
        );
    }

    private CmsPageVersionDto toVersionDto(CmsPageVersion v) {
        return new CmsPageVersionDto(
                v.getId(),
                v.getVersionNo(),
                v.getStatus(),
                v.getCreatedAt() != null ? v.getCreatedAt().toString() : null,
                v.getCreatedBy(),
                readBlocks(v.getId())
        );
    }

    private void validateBlocks(JsonNode blocks) {
        CmsBlockValidator.ValidationResult result = CmsBlockValidator.validate(blocks);
        if (!result.valid()) {
            throw new IllegalArgumentException("Invalid blocks: " + result.message());
        }
    }

    private String blocksJson(JsonNode blocks) {
        return blocks == null ? "[]" : blocks.toString();
    }

    private JsonNode readBlocks(UUID versionId) {
        if (versionId == null) return null;
        try {
            var v = versionRepository.findById(versionId).orElse(null);
            if (v == null || v.getBlocksJson() == null) return null;
            return objectMapper.readTree(v.getBlocksJson());
        } catch (Exception e) {
            return null;
        }
    }
}
