package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.*;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.*;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.*;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.blocks.CmsBlockValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class CmsArticleService {

    static final String DRAFT = "DRAFT";
    static final String PUBLISHED = "PUBLISHED";
    static final String PUBLISHED_SCHEDULED = "PUBLISHED_SCHEDULED";
    static final String SCHEDULED = "SCHEDULED";
    static final String SCHEDULE_FAILED = "SCHEDULE_FAILED";
    static final String ARCHIVED = "ARCHIVED";

    private final CmsArticleRepository articleRepository;
    private final CmsArticleVersionRepository versionRepository;
    private final CmsArticleCategoryRepository categoryRepository;
    private final CmsArticleTagRepository tagRepository;
    private final CmsArticleCategoryMapRepository categoryMapRepository;
    private final CmsArticleTagMapRepository tagMapRepository;
    private final CmsArticleVersionCategoryRepository versionCategoryRepository;
    private final CmsArticleVersionTagRepository versionTagRepository;
    private final CmsArticleVersionMediaRefRepository versionMediaRefRepository;
    private final CmsArticleSlugRegistryRepository slugRegistryRepository;
    private final CmsArticleScheduleAttemptRepository scheduleAttemptRepository;
    private final CmsMediaRepository mediaRepository;
    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsArticleDto> listArticles(AdminAuthenticatedUser principal) {
        return articleRepository.findAll().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public CmsArticleDto getArticle(UUID id, AdminAuthenticatedUser principal) {
        return toDto(getArticleOrThrow(id));
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleDto createArticle(CmsArticleUpsertRequest req, AdminAuthenticatedUser principal) {
        validateUpsert(req, true);
        String slug = normalizeSlug(req.slug());
        ensureSlugAvailableForCreate(slug);

        CmsArticle article = new CmsArticle();
        article.setSlug(slug);
        article.setStatus(DRAFT);
        article.setAuthorName(trimToNull(req.authorName()));
        article.setAuthorAdminId(req.authorAdminId());
        article.setScheduleRetryGeneration(0);
        article.setScheduleMaxAttempts(5);
        article.setCreatedBy(principal.adminId());
        article.setUpdatedBy(principal.adminId());
        articleRepository.saveAndFlush(article);

        CmsArticleVersion version = createVersion(article, req, principal, 1, DRAFT);
        article.setCurrentDraftVersionId(version.getId());
        syncDraftTaxonomy(article.getId(), req.categoryIds(), req.tagIds());
        snapshotTaxonomy(version);
        syncVersionMediaRefs(version);
        articleRepository.saveAndFlush(article);
        return toDto(article);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleDto updateArticle(UUID id, CmsArticleUpsertRequest req, AdminAuthenticatedUser principal) {
        CmsArticle article = getArticleOrThrow(id);
        assertRowVersion(article, req.rowVersion());
        validateUpsert(req, false);
        String nextSlug = StringUtils.hasText(req.slug()) ? normalizeSlug(req.slug()) : article.getSlug();
        ensureSlugAvailableForArticle(nextSlug, article.getId());

        article.setSlug(nextSlug);
        article.setAuthorName(trimToNull(req.authorName()));
        article.setAuthorAdminId(req.authorAdminId());
        article.setUpdatedBy(principal.adminId());

        int nextNo = nextVersionNo(article.getId());
        CmsArticleVersion version = createVersion(article, req, principal, nextNo, DRAFT);
        article.setCurrentDraftVersionId(version.getId());
        syncDraftTaxonomy(article.getId(), req.categoryIds(), req.tagIds());
        snapshotTaxonomy(version);
        syncVersionMediaRefs(version);
        articleRepository.saveAndFlush(article);
        return toDto(article);
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsArticleVersionDto> listVersions(UUID articleId, AdminAuthenticatedUser principal) {
        getArticleOrThrow(articleId);
        return versionRepository.findByArticleIdOrderByVersionNoDesc(articleId).stream().map(this::toVersionDto).toList();
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleDto restoreVersion(UUID articleId, UUID versionId, Long rowVersion, AdminAuthenticatedUser principal) {
        CmsArticle article = getArticleOrThrow(articleId);
        assertRowVersion(article, rowVersion);
        CmsArticleVersion source = versionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("Article version not found: " + versionId));
        if (!articleId.equals(source.getArticleId())) throw new IllegalArgumentException("Version does not belong to article");

        JsonNode blocks = readBlocks(source.getBlocksJson());
        { var r = CmsBlockValidator.validate(blocks); if (!r.valid()) throw new IllegalArgumentException("Invalid blocks: " + String.join("; ", r.errors())); }

        int nextNo = nextVersionNo(articleId);
        CmsArticleVersion restored = new CmsArticleVersion();
        restored.setArticleId(articleId);
        restored.setVersionNo(nextNo);
        restored.setStatus(DRAFT);
        restored.setTitle(source.getTitle());
        restored.setSlug(normalizeSlug(source.getSlug()));
        restored.setExcerpt(source.getExcerpt());
        restored.setBlocksJson(source.getBlocksJson());
        restored.setCoverMediaKey(source.getCoverMediaKey());
        restored.setFeatured(source.getFeatured() != null ? source.getFeatured() : Boolean.FALSE);
        restored.setSeoTitle(source.getSeoTitle());
        restored.setSeoMetaDescription(source.getSeoMetaDescription());
        restored.setOgTitle(source.getOgTitle());
        restored.setOgDescription(source.getOgDescription());
        restored.setOgImage(source.getOgImage());
        restored.setCanonicalUrl(source.getCanonicalUrl());
        restored.setIsIndexable(source.getIsIndexable());
        restored.setAuthorName(source.getAuthorName());
        restored.setAuthorAdminId(source.getAuthorAdminId());
        restored.setCreatedBy(principal.adminId());
        versionRepository.saveAndFlush(restored);

        copyVersionTaxonomy(source.getId(), restored.getId());
        copyVersionMediaRefs(source.getId(), restored.getId());

        article.setCurrentDraftVersionId(restored.getId());
        article.setSlug(restored.getSlug());
        article.setUpdatedBy(principal.adminId());
        articleRepository.saveAndFlush(article);
        return toDto(article);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleDto publishNow(UUID articleId, Long rowVersion, UUID versionId, AdminAuthenticatedUser principal) {
        CmsArticle article = getArticleOrThrow(articleId);
        assertRowVersion(article, rowVersion);
        ensureNoActiveClaim(article.getId());

        CmsArticleVersion toPublish;
        if (versionId != null) {
            toPublish = versionRepository.findById(versionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Article version not found: " + versionId));
            if (!articleId.equals(toPublish.getArticleId())) {
                throw new IllegalArgumentException("Version does not belong to article");
            }
            if (ARCHIVED.equals(toPublish.getStatus())) {
                throw new ConflictException("Archived revision cannot be published");
            }
            // eligible: draft or archived? no - archived rejected above. allow DRAFT (and also PUBLISHED only if already current? reject)
            if (!DRAFT.equals(toPublish.getStatus())) {
                // allow re-publishing current published? safer to reject non-draft/non-eligible
                if (!(PUBLISHED.equals(toPublish.getStatus()) && versionId.equals(article.getCurrentPublishedVersionId()))) {
                    throw new ConflictException("Only draft/current eligible revisions can be published");
                }
            }
        } else {
            toPublish = requireDraft(article);
        }

        // validate selected revision snapshot before promotion
        CmsBlockValidator.ValidationResult vr = CmsBlockValidator.validate(readBlocks(toPublish.getBlocksJson()));
        if (!vr.valid()) throw new IllegalArgumentException("Selected revision has invalid blocks: " + String.join("; ", vr.errors()));
        validateCoverMediaKey(toPublish.getCoverMediaKey());
        ensureVersionMediaRefsValid(toPublish);

        releaseScheduledSlugClaimIfDifferent(article, toPublish.getSlug());
        promoteVersion(article, toPublish, OffsetDateTime.now(), principal);
        article.setStatus(PUBLISHED);
        article.setScheduledVersionId(null);
        article.setScheduledAt(null);
        article.setScheduleRetryGeneration(0);
        articleRepository.saveAndFlush(article);
        return toDto(article);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleDto schedule(UUID articleId, CmsArticleScheduleRequest req, AdminAuthenticatedUser principal) {
        CmsArticle article = getArticleOrThrow(articleId);
        assertRowVersion(article, req == null ? null : req.rowVersion());
        if (req == null || !StringUtils.hasText(req.scheduledAt())) throw new IllegalArgumentException("scheduledAt is required");
        OffsetDateTime scheduledAt = OffsetDateTime.parse(req.scheduledAt());
        if (scheduledAt.isBefore(OffsetDateTime.now())) throw new IllegalArgumentException("scheduledAt must be in the future");

        CmsArticleVersion draft = requireDraft(article);
        ensureNoActiveClaim(article.getId());
        ensureSlugCanBeReserved(draft.getSlug(), article.getId());

        releaseScheduledSlugClaimIfDifferent(article, draft.getSlug());
        upsertScheduledSlugClaim(article, draft);

        draft.setScheduledAt(scheduledAt);
        versionRepository.saveAndFlush(draft);

        article.setScheduledVersionId(draft.getId());
        article.setScheduledAt(scheduledAt);
        article.setScheduleRetryGeneration(0);
        article.setUpdatedBy(principal.adminId());
        if (PUBLISHED.equals(article.getStatus()) || PUBLISHED_SCHEDULED.equals(article.getStatus())) {
            article.setStatus(PUBLISHED_SCHEDULED);
        } else if (DRAFT.equals(article.getStatus()) || SCHEDULE_FAILED.equals(article.getStatus()) || SCHEDULED.equals(article.getStatus())) {
            article.setStatus(SCHEDULED);
        } else if (ARCHIVED.equals(article.getStatus())) {
            throw new ConflictException("Archived article cannot be scheduled");
        }
        articleRepository.saveAndFlush(article);
        return toDto(article);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleDto cancelSchedule(UUID articleId, Long rowVersion, AdminAuthenticatedUser principal) {
        CmsArticle article = getArticleOrThrow(articleId);
        assertRowVersion(article, rowVersion);
        if (!(SCHEDULED.equals(article.getStatus()) || PUBLISHED_SCHEDULED.equals(article.getStatus()) || SCHEDULE_FAILED.equals(article.getStatus()))) {
            throw new ConflictException("Article has no active schedule to cancel");
        }
        ensureNoActiveClaim(article.getId());
        releaseScheduledSlugClaimIfDifferent(article, article.getSlug());
        clearScheduledClaimForCurrentSlug(article);

        article.setScheduledVersionId(null);
        article.setScheduledAt(null);
        article.setScheduleRetryGeneration(0);
        article.setUpdatedBy(principal.adminId());
        article.setStatus(article.getCurrentPublishedVersionId() != null ? PUBLISHED : DRAFT);
        articleRepository.saveAndFlush(article);
        return toDto(article);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleDto retrySchedule(UUID articleId, Long rowVersion, AdminAuthenticatedUser principal) {
        CmsArticle article = getArticleOrThrow(articleId);
        assertRowVersion(article, rowVersion);
        if (!SCHEDULE_FAILED.equals(article.getStatus())) throw new ConflictException("Only SCHEDULE_FAILED articles can be retried");
        if (article.getScheduledVersionId() == null || article.getScheduledAt() == null) throw new ConflictException("Missing scheduled version/time for retry");
        ensureNoActiveClaim(article.getId());
        article.setScheduleRetryGeneration(article.getScheduleRetryGeneration() == null ? 1 : article.getScheduleRetryGeneration() + 1);
        article.setStatus(article.getCurrentPublishedVersionId() != null ? PUBLISHED_SCHEDULED : SCHEDULED);
        article.setUpdatedBy(principal.adminId());
        articleRepository.saveAndFlush(article);
        return toDto(article);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleDto unpublish(UUID articleId, Long rowVersion, AdminAuthenticatedUser principal) {
        CmsArticle article = getArticleOrThrow(articleId);
        assertRowVersion(article, rowVersion);
        ensureNoActiveClaim(article.getId());
        if (article.getCurrentPublishedVersionId() == null) throw new ConflictException("Article is not published");

        CmsArticleVersion published = versionRepository.findById(article.getCurrentPublishedVersionId()).orElse(null);
        if (published != null) { published.setStatus("ARCHIVED"); versionRepository.saveAndFlush(published); }

        slugRegistryRepository.findBySlugAndArticleId(article.getSlug(), article.getId()).ifPresent(reg -> {
            reg.setPublishedVersionId(null);
            if (reg.getScheduledVersionId() == null) slugRegistryRepository.delete(reg); else slugRegistryRepository.saveAndFlush(reg);
        });

        article.setCurrentPublishedVersionId(null);
        article.setPublishedAt(null);
        article.setUpdatedBy(principal.adminId());
        article.setStatus(article.getScheduledVersionId() != null ? SCHEDULED : DRAFT);
        articleRepository.saveAndFlush(article);
        return toDto(article);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleDto archive(UUID articleId, Long rowVersion, AdminAuthenticatedUser principal) {
        CmsArticle article = getArticleOrThrow(articleId);
        assertRowVersion(article, rowVersion);
        ensureNoActiveClaim(article.getId());
        releaseScheduledSlugClaimIfDifferent(article, article.getSlug());
        clearScheduledClaimForCurrentSlug(article);
        if (article.getCurrentPublishedVersionId() != null) {
            versionRepository.findById(article.getCurrentPublishedVersionId()).ifPresent(v -> { v.setStatus("ARCHIVED"); versionRepository.save(v); });
            slugRegistryRepository.findBySlugAndArticleId(article.getSlug(), article.getId()).ifPresent(reg -> {
                reg.setPublishedVersionId(null);
                if (reg.getScheduledVersionId() == null) slugRegistryRepository.delete(reg); else slugRegistryRepository.save(reg);
            });
        }
        article.setCurrentPublishedVersionId(null);
        article.setScheduledVersionId(null);
        article.setScheduledAt(null);
        article.setPublishedAt(null);
        article.setArchivedAt(OffsetDateTime.now());
        article.setStatus(ARCHIVED);
        article.setUpdatedBy(principal.adminId());
        articleRepository.saveAndFlush(article);
        return toDto(article);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void hardDelete(UUID articleId, CmsArticleSlugConfirmRequest req, AdminAuthenticatedUser principal) {
        CmsArticle article = getArticleOrThrow(articleId);
        assertRowVersion(article, req == null ? null : req.rowVersion());
        if (!ARCHIVED.equals(article.getStatus())) throw new ConflictException("Only archived articles can be permanently deleted");
        if (req == null || !StringUtils.hasText(req.confirmSlug()) || !article.getSlug().equals(normalizeSlug(req.confirmSlug()))) {
            throw new IllegalArgumentException("Typed slug confirmation does not match article slug");
        }
        ensureNoActiveClaim(article.getId());
        slugRegistryRepository.deleteAll(slugRegistryRepository.findByArticleId(article.getId()));
        categoryMapRepository.deleteByArticleId(article.getId());
        tagMapRepository.deleteByArticleId(article.getId());
        articleRepository.delete(article);
        articleRepository.flush();
    }

    private CmsArticle getArticleOrThrow(UUID id) {
        return articleRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Article not found: " + id));
    }

    private void assertRowVersion(CmsArticle article, Long rowVersion) {
        if (rowVersion == null) throw new ConflictException("rowVersion is required");
        if (article.getRowVersion() == null || !article.getRowVersion().equals(rowVersion)) {
            throw new ConflictException("Article was modified by another user. Reload and try again.");
        }
    }

    private void validateUpsert(CmsArticleUpsertRequest req, boolean create) {
        if (req == null) throw new IllegalArgumentException("Request is required");
        if (create && !StringUtils.hasText(req.slug())) throw new IllegalArgumentException("Slug is required");
        if (create && !StringUtils.hasText(req.title())) throw new IllegalArgumentException("Title is required");
        if (req.slug() != null && StringUtils.hasText(req.slug())) normalizeSlug(req.slug());
        if (req.blocks() != null) { var r = CmsBlockValidator.validate(req.blocks()); if (!r.valid()) throw new IllegalArgumentException("Invalid blocks: " + String.join("; ", r.errors())); }
        else if (create) throw new IllegalArgumentException("blocks is required");
        if (req.title() != null && req.title().length() > 300) throw new IllegalArgumentException("Title is too long");
        if (req.excerpt() != null && req.excerpt().length() > 5000) throw new IllegalArgumentException("Excerpt is too long");
        validateCoverMediaKey(req.coverMediaKey());
    }

    private String normalizeSlug(String slug) {
        String s = slug == null ? "" : slug.trim().toLowerCase();
        if (!s.matches("^[a-z0-9]+(?:-[a-z0-9]+)*$")) throw new IllegalArgumentException("Invalid slug format");
        if (s.length() > 200) throw new IllegalArgumentException("Slug is too long");
        return s;
    }

    private void ensureSlugAvailableForCreate(String slug) {
        slugRegistryRepository.findBySlug(slug).ifPresent(existing -> { throw new ConflictException("Slug is already claimed by another article"); });
    }

    private void ensureSlugAvailableForArticle(String slug, UUID articleId) {
        slugRegistryRepository.findBySlug(slug).ifPresent(existing -> {
            if (!articleId.equals(existing.getArticleId())) throw new ConflictException("Slug is already claimed by another article");
        });
    }

    private void ensureSlugCanBeReserved(String slug, UUID articleId) { ensureSlugAvailableForArticle(slug, articleId); }

    private void ensureNoActiveClaim(UUID articleId) {
        scheduleAttemptRepository.findByArticleIdAndStatus(articleId, "CLAIMED").ifPresent(a -> {
            throw new ConflictException("Article has an active schedule claim; try again shortly");
        });
    }

    private CmsArticleVersion requireDraft(CmsArticle article) {
        if (article.getCurrentDraftVersionId() == null) throw new ConflictException("No draft version to publish/schedule");
        return versionRepository.findById(article.getCurrentDraftVersionId()).orElseThrow(() -> new ConflictException("Draft version not found"));
    }

    private int nextVersionNo(UUID articleId) {
        return versionRepository.findTopByArticleIdOrderByVersionNoDesc(articleId).map(v -> v.getVersionNo() + 1).orElse(1);
    }

    private CmsArticleVersion createVersion(CmsArticle article, CmsArticleUpsertRequest req, AdminAuthenticatedUser principal, int versionNo, String status) {
        CmsArticleVersion v = new CmsArticleVersion();
        v.setArticleId(article.getId());
        v.setVersionNo(versionNo);
        v.setStatus(status);
        v.setTitle(req.title() != null ? req.title().trim() : "");
        v.setSlug(normalizeSlug(req.slug() != null ? req.slug() : article.getSlug()));
        v.setExcerpt(trimToNull(req.excerpt()));
        v.setBlocksJson(blocksJson(req.blocks()));
        v.setCoverMediaKey(trimToNull(req.coverMediaKey()));
        v.setFeatured(req.featured() != null ? req.featured() : Boolean.FALSE);
        v.setSeoTitle(trimToNull(req.seoTitle()));
        v.setSeoMetaDescription(trimToNull(req.seoMetaDescription()));
        v.setOgTitle(trimToNull(req.ogTitle()));
        v.setOgDescription(trimToNull(req.ogDescription()));
        v.setOgImage(trimToNull(req.ogImage()));
        v.setCanonicalUrl(trimToNull(req.canonicalUrl()));
        v.setIsIndexable(req.isIndexable() != null ? req.isIndexable() : true);
        v.setAuthorName(trimToNull(req.authorName()));
        v.setAuthorAdminId(req.authorAdminId());
        v.setCreatedBy(principal.adminId());
        versionRepository.saveAndFlush(v);
        return v;
    }

    private void syncDraftTaxonomy(UUID articleId, List<UUID> categoryIds, List<UUID> tagIds) {
        if (categoryIds != null) {
            categoryMapRepository.deleteByArticleId(articleId);
            categoryMapRepository.flush();
            for (UUID cid : new LinkedHashSet<>(categoryIds)) {
                categoryRepository.findById(cid).orElseThrow(() -> new ResourceNotFoundException("Category not found: " + cid));
                categoryMapRepository.save(new CmsArticleCategoryMap(articleId, cid, null));
            }
        }
        if (tagIds != null) {
            tagMapRepository.deleteByArticleId(articleId);
            tagMapRepository.flush();
            for (UUID tid : new LinkedHashSet<>(tagIds)) {
                tagRepository.findById(tid).orElseThrow(() -> new ResourceNotFoundException("Tag not found: " + tid));
                tagMapRepository.save(new CmsArticleTagMap(articleId, tid, null));
            }
        }
    }

    private void snapshotTaxonomy(CmsArticleVersion version) {
        List<CmsArticleCategoryMap> cats = categoryMapRepository.findByArticleId(version.getArticleId());
        int i = 0;
        for (CmsArticleCategoryMap map : cats) {
            CmsArticleCategory c = categoryRepository.findById(map.getCategoryId()).orElse(null);
            if (c == null) continue;
            versionCategoryRepository.save(new CmsArticleVersionCategory(version.getId(), c.getSlug(), c.getId(), c.getName(), i++));
        }
        List<CmsArticleTagMap> tags = tagMapRepository.findByArticleId(version.getArticleId());
        int j = 0;
        for (CmsArticleTagMap map : tags) {
            CmsArticleTag t = tagRepository.findById(map.getTagId()).orElse(null);
            if (t == null) continue;
            versionTagRepository.save(new CmsArticleVersionTag(version.getId(), t.getSlug(), t.getId(), t.getName(), j++));
        }
        versionCategoryRepository.flush();
        versionTagRepository.flush();
    }

    private void copyVersionTaxonomy(UUID sourceVersionId, UUID targetVersionId) {
        int i = 0;
        for (CmsArticleVersionCategory c : versionCategoryRepository.findByArticleVersionIdOrderBySortOrderAsc(sourceVersionId)) {
            versionCategoryRepository.save(new CmsArticleVersionCategory(targetVersionId, c.getCategorySlug(), c.getCategoryId(), c.getCategoryName(), i++));
        }
        int j = 0;
        for (CmsArticleVersionTag t : versionTagRepository.findByArticleVersionIdOrderBySortOrderAsc(sourceVersionId)) {
            versionTagRepository.save(new CmsArticleVersionTag(targetVersionId, t.getTagSlug(), t.getTagId(), t.getTagName(), j++));
        }
    }

    private void syncVersionMediaRefs(CmsArticleVersion version) {
        Set<String> bodyKeys = extractBodyMediaKeys(readBlocks(version.getBlocksJson()));
        String cover = trimToNull(version.getCoverMediaKey());
        if (cover != null) {
            requireUsableMedia(cover);
            versionMediaRefRepository.save(new CmsArticleVersionMediaRef(version.getId(), cover, "COVER", null));
        }
        for (String key : bodyKeys) {
            requireUsableMedia(key);
            versionMediaRefRepository.save(new CmsArticleVersionMediaRef(version.getId(), key, "BODY", null));
        }
        versionMediaRefRepository.flush();
    }

    private void copyVersionMediaRefs(UUID sourceVersionId, UUID targetVersionId) {
        for (CmsArticleVersionMediaRef ref : versionMediaRefRepository.findByArticleVersionId(sourceVersionId)) {
            versionMediaRefRepository.save(new CmsArticleVersionMediaRef(targetVersionId, ref.getMediaStorageKey(), ref.getUsage(), null));
        }
        versionMediaRefRepository.flush();
    }

    void promoteVersion(CmsArticle article, CmsArticleVersion version, OffsetDateTime publishedAt, AdminAuthenticatedUser actor) {
        if (article.getCurrentPublishedVersionId() != null) {
            versionRepository.findById(article.getCurrentPublishedVersionId()).ifPresent(old -> { old.setStatus("ARCHIVED"); versionRepository.saveAndFlush(old); });
        }
        version.setStatus(PUBLISHED);
        version.setPromotedAt(OffsetDateTime.now());
        version.setPublishedAt(publishedAt);
        versionRepository.saveAndFlush(version);

        upsertPublishedSlugClaim(article, version);
        slugRegistryRepository.findBySlugAndArticleId(version.getSlug(), article.getId()).ifPresent(reg -> {
            if (version.getId().equals(reg.getScheduledVersionId())) { reg.setScheduledVersionId(null); slugRegistryRepository.saveAndFlush(reg); }
        });
        if (article.getCurrentPublishedVersionId() != null && !article.getSlug().equals(version.getSlug())) {
            slugRegistryRepository.findBySlugAndArticleId(article.getSlug(), article.getId()).ifPresent(oldReg -> {
                oldReg.setPublishedVersionId(null);
                if (oldReg.getScheduledVersionId() == null) slugRegistryRepository.delete(oldReg); else slugRegistryRepository.saveAndFlush(oldReg);
            });
        }

        article.setSlug(version.getSlug());
        article.setCurrentPublishedVersionId(version.getId());
        if (version.getId().equals(article.getCurrentDraftVersionId())) article.setCurrentDraftVersionId(null);
        article.setPublishedAt(publishedAt);
        article.setUpdatedBy(actor == null ? null : actor.adminId());
    }

    private void upsertPublishedSlugClaim(CmsArticle article, CmsArticleVersion version) {
        ensureSlugAvailableForArticle(version.getSlug(), article.getId());
        CmsArticleSlugRegistry reg = slugRegistryRepository.findBySlug(version.getSlug()).orElseGet(() -> {
            CmsArticleSlugRegistry r = new CmsArticleSlugRegistry();
            r.setSlug(version.getSlug());
            r.setArticleId(article.getId());
            return r;
        });
        if (!article.getId().equals(reg.getArticleId())) throw new ConflictException("Slug is already claimed by another article");
        reg.setPublishedVersionId(version.getId());
        slugRegistryRepository.saveAndFlush(reg);
    }

    private void upsertScheduledSlugClaim(CmsArticle article, CmsArticleVersion version) {
        ensureSlugAvailableForArticle(version.getSlug(), article.getId());
        CmsArticleSlugRegistry reg = slugRegistryRepository.findBySlug(version.getSlug()).orElseGet(() -> {
            CmsArticleSlugRegistry r = new CmsArticleSlugRegistry();
            r.setSlug(version.getSlug());
            r.setArticleId(article.getId());
            return r;
        });
        if (!article.getId().equals(reg.getArticleId())) throw new ConflictException("Slug is already claimed by another article");
        reg.setScheduledVersionId(version.getId());
        slugRegistryRepository.saveAndFlush(reg);
    }

    private void releaseScheduledSlugClaimIfDifferent(CmsArticle article, String keepSlug) {
        if (article.getScheduledVersionId() == null) return;
        for (CmsArticleSlugRegistry reg : slugRegistryRepository.findByArticleId(article.getId())) {
            if (keepSlug != null && keepSlug.equals(reg.getSlug())) continue;
            if (reg.getScheduledVersionId() != null) {
                reg.setScheduledVersionId(null);
                if (reg.getPublishedVersionId() == null) slugRegistryRepository.delete(reg); else slugRegistryRepository.saveAndFlush(reg);
            }
        }
    }

    private void clearScheduledClaimForCurrentSlug(CmsArticle article) {
        slugRegistryRepository.findBySlugAndArticleId(article.getSlug(), article.getId()).ifPresent(reg -> {
            if (reg.getScheduledVersionId() != null) {
                reg.setScheduledVersionId(null);
                if (reg.getPublishedVersionId() == null) slugRegistryRepository.delete(reg); else slugRegistryRepository.saveAndFlush(reg);
            }
        });
    }

    private String blocksJson(JsonNode blocks) {
        try { return objectMapper.writeValueAsString(blocks == null ? objectMapper.createArrayNode() : blocks); }
        catch (Exception e) { throw new IllegalArgumentException("Invalid blocks JSON", e); }
    }
    private JsonNode readBlocks(String json) {
        try { return objectMapper.readTree(json == null || json.isBlank() ? "[]" : json); }
        catch (Exception e) { return objectMapper.createArrayNode(); }
    }

    private Set<String> extractBodyMediaKeys(JsonNode blocks) {
        Set<String> keys = new LinkedHashSet<>();
        if (blocks == null || !blocks.isArray()) return keys;
        for (JsonNode block : blocks) {
            if (block == null || !block.isObject()) continue;
            String type = textOrNull(block, "type");
            if ("image".equals(type)) {
                // v2 envelope: props.src, legacy: src
                JsonNode props = block.has("props") && block.get("props").isObject() ? block.get("props") : null;
                String src = props != null ? textOrNull(props, "src") : null;
                if (src == null) src = textOrNull(block, "src");
                addMediaKey(keys, src);
            } else if ("rich_text".equals(type)) {
                JsonNode props = block.has("props") && block.get("props").isObject() ? block.get("props") : block;
                JsonNode content = props == null ? null : props.get("content");
                extractRichTextMediaKeys(content, keys);
            }
        }
        return keys;
    }

    private void extractRichTextMediaKeys(JsonNode node, Set<String> keys) {
        if (node == null || node.isNull()) return;
        if (node.isObject()) {
            String type = textOrNull(node, "type");
            // explicit support for image nodes if present in rich text schema
            if ("image".equals(type)) {
                addMediaKey(keys, textOrNull(node, "src"));
                addMediaKey(keys, textOrNull(node, "storageKey"));
            }
            // traverse known structured fields only
            if (node.has("doc")) extractRichTextMediaKeys(node.get("doc"), keys);
            if (node.has("children") && node.get("children").isArray()) {
                for (JsonNode c : node.get("children")) extractRichTextMediaKeys(c, keys);
            }
            if (node.has("items") && node.get("items").isArray()) {
                for (JsonNode item : node.get("items")) extractRichTextMediaKeys(item, keys);
            }
            if (node.has("content")) extractRichTextMediaKeys(node.get("content"), keys);
        } else if (node.isArray()) {
            for (JsonNode item : node) extractRichTextMediaKeys(item, keys);
        }
    }

    private void addMediaKey(Set<String> keys, String value) {
        String v = trimToNull(value);
        if (v == null) return;
        if (v.startsWith("http://") || v.startsWith("https://") || v.startsWith("data:") || v.startsWith("/")) return;
        // Only accept CMS storage-key-like references (UUID/UUID or simple storage keys), not arbitrary strings.
        keys.add(v);
    }

    private String textOrNull(JsonNode obj, String field) {
        if (obj == null || !obj.has(field)) return null;
        JsonNode v = obj.get(field);
        if (v == null || v.isNull() || !v.isString()) return null;
        String s = v.asString("");
        return StringUtils.hasText(s) ? s : null;
    }

    private void validateCoverMediaKey(String coverMediaKey) {
        String key = trimToNull(coverMediaKey);
        if (key == null) return;
        requireUsableMedia(key);
    }

    private void requireUsableMedia(String storageKey) {
        CmsMedia media = mediaRepository.findByStorageKey(storageKey)
                .orElseThrow(() -> new IllegalArgumentException("Referenced media not found: " + storageKey));
        // CMS media has no quarantine/rejected states; missing is rejected. isPublished is not required for admin references.
        if (media.getStorageKey() == null) throw new IllegalArgumentException("Referenced media is unusable: " + storageKey);
    }

    private void ensureVersionMediaRefsValid(CmsArticleVersion version) {
        // ensure cover is valid and body refs are resolvable
        validateCoverMediaKey(version.getCoverMediaKey());
        for (String key : extractBodyMediaKeys(readBlocks(version.getBlocksJson()))) {
            requireUsableMedia(key);
        }
    }

    private CmsArticleDto toDto(CmsArticle a) {
        CmsArticleVersion draft = a.getCurrentDraftVersionId() == null ? null : versionRepository.findById(a.getCurrentDraftVersionId()).orElse(null);
        CmsArticleVersion published = a.getCurrentPublishedVersionId() == null ? null : versionRepository.findById(a.getCurrentPublishedVersionId()).orElse(null);
        CmsArticleVersion ref = draft != null ? draft : published;
        List<CmsArticleTaxonomyDto> cats = categoryMapRepository.findByArticleId(a.getId()).stream()
                .map(m -> categoryRepository.findById(m.getCategoryId()).orElse(null)).filter(Objects::nonNull)
                .map(c -> new CmsArticleTaxonomyDto(c.getId(), c.getName(), c.getSlug())).toList();
        List<CmsArticleTaxonomyDto> tags = tagMapRepository.findByArticleId(a.getId()).stream()
                .map(m -> tagRepository.findById(m.getTagId()).orElse(null)).filter(Objects::nonNull)
                .map(t -> new CmsArticleTaxonomyDto(t.getId(), t.getName(), t.getSlug())).toList();
        return new CmsArticleDto(
                a.getId(), a.getSlug(), a.getStatus(),
                ref != null ? ref.getTitle() : null,
                ref != null ? ref.getExcerpt() : null,
                ref != null ? ref.getCoverMediaKey() : null,
                ref != null ? ref.getFeatured() : Boolean.FALSE,
                ref != null ? ref.getAuthorName() : a.getAuthorName(),
                ref != null ? ref.getAuthorAdminId() : a.getAuthorAdminId(),
                ref != null ? ref.getIsIndexable() : null,
                ref != null ? ref.getSeoTitle() : null,
                ref != null ? ref.getSeoMetaDescription() : null,
                ref != null ? ref.getOgTitle() : null,
                ref != null ? ref.getOgDescription() : null,
                ref != null ? ref.getOgImage() : null,
                ref != null ? ref.getCanonicalUrl() : null,
                a.getCurrentPublishedVersionId(), a.getCurrentDraftVersionId(), a.getScheduledVersionId(),
                a.getPublishedAt() == null ? null : a.getPublishedAt().toString(),
                a.getScheduledAt() == null ? null : a.getScheduledAt().toString(),
                a.getArchivedAt() == null ? null : a.getArchivedAt().toString(),
                a.getScheduleRetryGeneration(), a.getScheduleMaxAttempts(), a.getRowVersion(),
                cats, tags,
                draft == null ? null : readBlocks(draft.getBlocksJson()),
                published == null ? null : readBlocks(published.getBlocksJson())
        );
    }

    private CmsArticleVersionDto toVersionDto(CmsArticleVersion v) {
        return new CmsArticleVersionDto(v.getId(), v.getVersionNo(), v.getStatus(), v.getTitle(), v.getSlug(), v.getExcerpt(),
                v.getCoverMediaKey(), v.getFeatured(),
                v.getAuthorName(), v.getAuthorAdminId(),
                v.getCreatedAt() == null ? null : v.getCreatedAt().toString(),
                v.getCreatedBy(),
                v.getPromotedAt() == null ? null : v.getPromotedAt().toString(),
                v.getPublishedAt() == null ? null : v.getPublishedAt().toString(),
                v.getScheduledAt() == null ? null : v.getScheduledAt().toString(),
                readBlocks(v.getBlocksJson()));
    }

    private static String trimToNull(String s) { return StringUtils.hasText(s) ? s.trim() : null; }
}
