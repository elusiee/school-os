package com.empuci.school_mgt_system.modules.admin.controller.websitecms;

import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsMediaDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsMediaUploadRequest;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsNavItemDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsNavItemUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageVersionDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsSettingsDto;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsAuditService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsMediaService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsNavService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsPageService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsSettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/cms")
@RequiredArgsConstructor
public class CmsAdminController {

    private final CmsPageService pageService;
    private final CmsMediaService mediaService;
    private final CmsNavService navService;
    private final CmsSettingsService settingsService;
    private final CmsAuditService auditService;

    // ------------------------------------------------------------------
    // Pages
    // ------------------------------------------------------------------

    @GetMapping("/pages")
    @PreAuthorize("hasAuthority('CMS_PAGE_VIEW')")
    public ResponseEntity<List<CmsPageDto>> listPages(@AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(pageService.listPages(principal));
    }

    @GetMapping("/pages/{slug}")
    @PreAuthorize("hasAuthority('CMS_PAGE_VIEW')")
    public ResponseEntity<CmsPageDto> getPage(@PathVariable String slug,
                                              @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(pageService.getPage(slug, principal));
    }

    @PostMapping("/pages")
    @PreAuthorize("hasAuthority('CMS_PAGE_CREATE')")
    public ResponseEntity<CmsPageDto> createPage(
            @RequestBody @Valid CmsPageUpsertRequest req,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsPageDto dto = pageService.createPage(req, principal);
        auditService.log(principal, "CMS_PAGE_CREATE", "cms_page", dto.slug(),
                Map.of("slug", dto.slug(), "title", dto.title()));
        return ResponseEntity.ok(dto);
    }

    @PutMapping("/pages/{slug}")
    @PreAuthorize("hasAuthority('CMS_PAGE_EDIT')")
    public ResponseEntity<CmsPageDto> updatePage(@PathVariable String slug,
                                                 @RequestBody @Valid CmsPageUpsertRequest req,
                                                 @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsPageDto dto = pageService.updatePage(slug, req, principal);
        auditService.log(principal, "CMS_PAGE_EDIT", "cms_page", slug,
                Map.of("slug", dto.slug(), "title", dto.title()));
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/pages/{slug}/publish")
    @PreAuthorize("hasAuthority('CMS_PAGE_PUBLISH')")
    public ResponseEntity<Void> publishPage(@PathVariable String slug,
                                            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        pageService.publishPage(slug, principal);
        auditService.log(principal, "CMS_PAGE_PUBLISH", "cms_page", slug,
                Map.of("slug", slug));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pages/{slug}/unpublish")
    @PreAuthorize("hasAuthority('CMS_PAGE_PUBLISH')")
    public ResponseEntity<Void> unpublishPage(@PathVariable String slug,
                                              @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        pageService.unpublishPage(slug, principal);
        auditService.log(principal, "CMS_PAGE_UNPUBLISH", "cms_page", slug,
                Map.of("slug", slug));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pages/{slug}/archive")
    @PreAuthorize("hasAuthority('CMS_PAGE_DELETE')")
    public ResponseEntity<Void> archivePage(@PathVariable String slug,
                                            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        pageService.archivePage(slug, principal);
        auditService.log(principal, "CMS_PAGE_ARCHIVE", "cms_page", slug,
                Map.of("slug", slug));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/pages/{slug}/unarchive")
    @PreAuthorize("hasAuthority('CMS_PAGE_DELETE')")
    public ResponseEntity<Void> unarchivePage(@PathVariable String slug,
                                              @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        pageService.unarchivePage(slug, principal);
        auditService.log(principal, "CMS_PAGE_UNARCHIVE", "cms_page", slug,
                Map.of("slug", slug));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/pages/{slug}/versions")
    @PreAuthorize("hasAuthority('CMS_PAGE_VIEW')")
    public ResponseEntity<List<CmsPageVersionDto>> listVersions(@PathVariable String slug,
                                                                @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(pageService.listVersions(slug, principal));
    }

    @PostMapping("/pages/{slug}/versions/{versionId}/restore")
    @PreAuthorize("hasAuthority('CMS_REVISION_RESTORE')")
    public ResponseEntity<Void> restoreVersion(@PathVariable String slug,
                                               @PathVariable UUID versionId,
                                               @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        pageService.restoreVersion(slug, versionId, principal);
        auditService.log(principal, "CMS_REVISION_RESTORE", "cms_page_version", versionId.toString(),
                Map.of("slug", slug, "versionId", versionId.toString()));
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------
    // Media
    // ------------------------------------------------------------------

    @GetMapping("/media")
    @PreAuthorize("hasAuthority('CMS_MEDIA_VIEW')")
    public ResponseEntity<List<CmsMediaDto>> listMedia(@AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(mediaService.listMedia(principal));
    }

    @PostMapping("/media")
    @PreAuthorize("hasAuthority('CMS_MEDIA_UPLOAD')")
    public ResponseEntity<CmsMediaDto> uploadMedia(
            @RequestPart("file") MultipartFile file,
            @RequestPart("request") CmsMediaUploadRequest req,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsMediaDto dto = mediaService.uploadMedia(file, req, principal);
        auditService.log(principal, "CMS_MEDIA_UPLOAD", "cms_media", dto.id().toString(),
                Map.of("storageKey", dto.storageKey(), "filename", dto.originalFilename()));
        return ResponseEntity.ok(dto);
    }

    @DeleteMapping("/media/{id}")
    @PreAuthorize("hasAuthority('CMS_MEDIA_DELETE')")
    public ResponseEntity<Void> deleteMedia(@PathVariable UUID id,
                                            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        mediaService.deleteMedia(id, principal);
        auditService.log(principal, "CMS_MEDIA_DELETE", "cms_media", id.toString(),
                Map.of("id", id.toString()));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/media/{id}/toggle-publish")
    @PreAuthorize("hasAuthority('CMS_MEDIA_UPLOAD')")
    public ResponseEntity<Void> togglePublish(@PathVariable UUID id,
                                              @RequestParam boolean publish,
                                              @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        mediaService.togglePublish(id, publish, principal);
        auditService.log(principal, publish ? "CMS_MEDIA_PUBLISH" : "CMS_MEDIA_UNPUBLISH",
                "cms_media", id.toString(), Map.of("id", id.toString(), "publish", publish));
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------
    // Navigation
    // ------------------------------------------------------------------

    @GetMapping("/nav")
    @PreAuthorize("hasAuthority('CMS_PAGE_VIEW')")
    public ResponseEntity<List<CmsNavItemDto>> listNav(@AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(navService.listNav(principal));
    }

    @PostMapping("/nav")
    @PreAuthorize("hasAuthority('CMS_NAV_EDIT')")
    public ResponseEntity<CmsNavItemDto> createNavItem(
            @RequestBody @Valid CmsNavItemUpsertRequest req,
            @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsNavItemDto dto = navService.createNavItem(req, principal);
        auditService.log(principal, "CMS_NAV_CREATE", "cms_nav_item", dto.id().toString(),
                Map.of("label", dto.label(), "url", dto.url()));
        return ResponseEntity.ok(dto);
    }

    @PutMapping("/nav/{id}")
    @PreAuthorize("hasAuthority('CMS_NAV_EDIT')")
    public ResponseEntity<CmsNavItemDto> updateNavItem(@PathVariable UUID id,
                                                       @RequestBody @Valid CmsNavItemUpsertRequest req,
                                                       @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsNavItemDto dto = navService.updateNavItem(id, req, principal);
        auditService.log(principal, "CMS_NAV_UPDATE", "cms_nav_item", id.toString(),
                Map.of("label", dto.label(), "url", dto.url()));
        return ResponseEntity.ok(dto);
    }

    @DeleteMapping("/nav/{id}")
    @PreAuthorize("hasAuthority('CMS_NAV_EDIT')")
    public ResponseEntity<Void> deleteNavItem(@PathVariable UUID id,
                                              @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        navService.deleteNavItem(id, principal);
        auditService.log(principal, "CMS_NAV_DELETE", "cms_nav_item", id.toString(),
                Map.of("id", id.toString()));
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------
    // Settings
    // ------------------------------------------------------------------

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('CMS_SETTINGS_EDIT')")
    public ResponseEntity<List<CmsSettingsDto>> listSettings(@AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return ResponseEntity.ok(settingsService.listSettings(principal));
    }

    @PutMapping("/settings/{key}")
    @PreAuthorize("hasAuthority('CMS_SETTINGS_EDIT')")
    public ResponseEntity<CmsSettingsDto> upsertSetting(@PathVariable String key,
                                                        @RequestBody Map<String, Object> value,
                                                        @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        CmsSettingsDto dto = settingsService.upsertSetting(key, value, principal);
        auditService.log(principal, "CMS_SETTING_UPDATE", "cms_setting", key,
                Map.of("key", key));
        return ResponseEntity.ok(dto);
    }

    @DeleteMapping("/settings/{key}")
    @PreAuthorize("hasAuthority('CMS_SETTINGS_EDIT')")
    public ResponseEntity<Void> deleteSetting(@PathVariable String key,
                                              @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        settingsService.deleteSetting(key, principal);
        auditService.log(principal, "CMS_SETTING_DELETE", "cms_setting", key,
                Map.of("key", key));
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------
    // Audit log
    // ------------------------------------------------------------------

    @GetMapping("/audit-log")
    @PreAuthorize("hasAuthority('CMS_PAGE_VIEW')")
    public ResponseEntity<List<com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsAuditLogDto>> listAuditLog(
            @AuthenticationPrincipal AdminAuthenticatedUser principal,
            @RequestParam(defaultValue = "100") int limit) {
        return ResponseEntity.ok(auditService.listAuditLog(principal, limit));
    }
}