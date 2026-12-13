package com.empuci.school_mgt_system.modules.admin.controller.websitecms;

import com.empuci.school_mgt_system.modules.admin.dto.websitecms.*;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsArticleService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsArticleTaxonomyService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsAuditService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/cms")
@RequiredArgsConstructor
public class CmsArticleAdminController {

    private final CmsArticleService articleService;
    private final CmsArticleTaxonomyService taxonomyService;
    private final CmsAuditService auditService;

    @GetMapping("/articles")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_VIEW')")
    public ResponseEntity<List<CmsArticleDto>> listArticles(@AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(articleService.listArticles(principal));
    }

    @PostMapping("/articles")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_CREATE')")
    public ResponseEntity<CmsArticleDto> createArticle(@RequestBody @Valid CmsArticleUpsertRequest req,
                                                       @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleDto dto = articleService.createArticle(req, principal);
        auditService.log(principal, "CMS_ARTICLE_CREATE", "cms_article", dto.id().toString(), Map.of("slug", dto.slug(), "title", dto.title()));
        return ResponseEntity.ok(dto);
    }

    @GetMapping("/articles/{id}")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_VIEW')")
    public ResponseEntity<CmsArticleDto> getArticle(@PathVariable UUID id, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(articleService.getArticle(id, principal));
    }

    @PutMapping("/articles/{id}")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_EDIT')")
    public ResponseEntity<CmsArticleDto> updateArticle(@PathVariable UUID id,
                                                       @RequestBody @Valid CmsArticleUpsertRequest req,
                                                       @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleDto dto = articleService.updateArticle(id, req, principal);
        auditService.log(principal, "CMS_ARTICLE_EDIT", "cms_article", dto.id().toString(), Map.of("slug", dto.slug(), "rowVersion", dto.rowVersion()));
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/articles/{id}/publish")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_PUBLISH')")
    public ResponseEntity<CmsArticleDto> publish(@PathVariable UUID id,
                                                 @RequestBody(required = false) CmsArticlePublishRequest req,
                                                 @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleDto dto = articleService.publishNow(id, req == null ? null : req.rowVersion(), req == null ? null : req.versionId(), principal);
        auditService.log(principal, "CMS_ARTICLE_PUBLISH", "cms_article", id.toString(), Map.of("slug", dto.slug(), "status", dto.status()));
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/articles/{id}/schedule")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_PUBLISH')")
    public ResponseEntity<CmsArticleDto> schedule(@PathVariable UUID id,
                                                  @RequestBody CmsArticleScheduleRequest req,
                                                  @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleDto dto = articleService.schedule(id, req, principal);
        auditService.log(principal, "CMS_ARTICLE_SCHEDULE", "cms_article", id.toString(), Map.of("slug", dto.slug(), "scheduledAt", dto.scheduledAt()));
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/articles/{id}/schedule/cancel")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_PUBLISH')")
    public ResponseEntity<CmsArticleDto> cancelSchedule(@PathVariable UUID id,
                                                        @RequestBody(required = false) CmsArticleSlugConfirmRequest req,
                                                        @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleDto dto = articleService.cancelSchedule(id, req == null ? null : req.rowVersion(), principal);
        auditService.log(principal, "CMS_ARTICLE_SCHEDULE_CANCEL", "cms_article", id.toString(), Map.of("slug", dto.slug()));
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/articles/{id}/schedule/retry")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_PUBLISH')")
    public ResponseEntity<CmsArticleDto> retrySchedule(@PathVariable UUID id,
                                                      @RequestBody(required = false) CmsArticleSlugConfirmRequest req,
                                                      @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleDto dto = articleService.retrySchedule(id, req == null ? null : req.rowVersion(), principal);
        auditService.log(principal, "CMS_ARTICLE_SCHEDULE_RETRY", "cms_article", id.toString(), Map.of("slug", dto.slug(), "retryGeneration", dto.scheduleRetryGeneration()));
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/articles/{id}/unpublish")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_PUBLISH')")
    public ResponseEntity<CmsArticleDto> unpublish(@PathVariable UUID id,
                                                   @RequestBody(required = false) CmsArticleSlugConfirmRequest req,
                                                   @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleDto dto = articleService.unpublish(id, req == null ? null : req.rowVersion(), principal);
        auditService.log(principal, "CMS_ARTICLE_UNPUBLISH", "cms_article", id.toString(), Map.of("slug", dto.slug()));
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/articles/{id}/archive")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_ARCHIVE')")
    public ResponseEntity<CmsArticleDto> archive(@PathVariable UUID id,
                                                 @RequestBody(required = false) CmsArticleSlugConfirmRequest req,
                                                 @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleDto dto = articleService.archive(id, req == null ? null : req.rowVersion(), principal);
        auditService.log(principal, "CMS_ARTICLE_ARCHIVE", "cms_article", id.toString(), Map.of("slug", dto.slug()));
        return ResponseEntity.ok(dto);
    }

    @DeleteMapping("/articles/{id}")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_HARD_DELETE')")
    public ResponseEntity<Void> hardDelete(@PathVariable UUID id,
                                           @RequestBody CmsArticleSlugConfirmRequest req,
                                           @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        articleService.hardDelete(id, req, principal);
        auditService.log(principal, "CMS_ARTICLE_HARD_DELETE", "cms_article", id.toString(), Map.of("id", id.toString()));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/articles/{id}/versions")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_VIEW')")
    public ResponseEntity<List<CmsArticleVersionDto>> listVersions(@PathVariable UUID id, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(articleService.listVersions(id, principal));
    }

    @PostMapping("/articles/{id}/versions/{versionId}/restore")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_REVISION_RESTORE')")
    public ResponseEntity<CmsArticleDto> restoreVersion(@PathVariable UUID id,
                                                       @PathVariable UUID versionId,
                                                       @RequestBody(required = false) CmsArticleSlugConfirmRequest req,
                                                       @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleDto dto = articleService.restoreVersion(id, versionId, req == null ? null : req.rowVersion(), principal);
        auditService.log(principal, "CMS_ARTICLE_REVISION_RESTORE", "cms_article_version", versionId.toString(), Map.of("articleId", id.toString(), "versionId", versionId.toString()));
        return ResponseEntity.ok(dto);
    }

    @GetMapping("/article-categories")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_VIEW')")
    public ResponseEntity<List<CmsArticleTaxonomyDto>> listCategories() { return ResponseEntity.ok(taxonomyService.listCategories()); }

    @PostMapping("/article-categories")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_CATEGORY_MANAGE')")
    public ResponseEntity<CmsArticleTaxonomyDto> createCategory(@RequestBody @Valid CmsArticleCategoryUpsertRequest req,
                                                                @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleTaxonomyDto dto = taxonomyService.createCategory(req, principal);
        auditService.log(principal, "CMS_ARTICLE_CATEGORY_CREATE", "cms_article_category", dto.id().toString(), Map.of("slug", dto.slug()));
        return ResponseEntity.ok(dto);
    }

    @PutMapping("/article-categories/{id}")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_CATEGORY_MANAGE')")
    public ResponseEntity<CmsArticleTaxonomyDto> updateCategory(@PathVariable UUID id,
                                                                @RequestBody @Valid CmsArticleCategoryUpsertRequest req,
                                                                @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleTaxonomyDto dto = taxonomyService.updateCategory(id, req, principal);
        auditService.log(principal, "CMS_ARTICLE_CATEGORY_UPDATE", "cms_article_category", id.toString(), Map.of("slug", dto.slug()));
        return ResponseEntity.ok(dto);
    }

    @DeleteMapping("/article-categories/{id}")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_CATEGORY_MANAGE')")
    public ResponseEntity<Void> deleteCategory(@PathVariable UUID id, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        taxonomyService.deleteCategory(id);
        auditService.log(principal, "CMS_ARTICLE_CATEGORY_DELETE", "cms_article_category", id.toString(), Map.of("id", id.toString()));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/article-tags")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_VIEW')")
    public ResponseEntity<List<CmsArticleTaxonomyDto>> listTags() { return ResponseEntity.ok(taxonomyService.listTags()); }

    @PostMapping("/article-tags")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_TAG_MANAGE')")
    public ResponseEntity<CmsArticleTaxonomyDto> createTag(@RequestBody @Valid CmsArticleTagUpsertRequest req,
                                                           @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleTaxonomyDto dto = taxonomyService.createTag(req, principal);
        auditService.log(principal, "CMS_ARTICLE_TAG_CREATE", "cms_article_tag", dto.id().toString(), Map.of("slug", dto.slug()));
        return ResponseEntity.ok(dto);
    }

    @PutMapping("/article-tags/{id}")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_TAG_MANAGE')")
    public ResponseEntity<CmsArticleTaxonomyDto> updateTag(@PathVariable UUID id,
                                                           @RequestBody @Valid CmsArticleTagUpsertRequest req,
                                                           @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsArticleTaxonomyDto dto = taxonomyService.updateTag(id, req, principal);
        auditService.log(principal, "CMS_ARTICLE_TAG_UPDATE", "cms_article_tag", id.toString(), Map.of("slug", dto.slug()));
        return ResponseEntity.ok(dto);
    }

    @DeleteMapping("/article-tags/{id}")
    @PreAuthorize("hasAuthority('CMS_ARTICLE_TAG_MANAGE')")
    public ResponseEntity<Void> deleteTag(@PathVariable UUID id, @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        taxonomyService.deleteTag(id);
        auditService.log(principal, "CMS_ARTICLE_TAG_DELETE", "cms_article_tag", id.toString(), Map.of("id", id.toString()));
        return ResponseEntity.noContent().build();
    }
}
