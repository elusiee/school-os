package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.DocsFileService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/**
 * Platform-admin file editor for the handbook. Articles are JSON files in the docs portal's
 * content directory, not database snapshots; writes are audited with the admin id.
 */
@RestController
@RequestMapping("/docs/files")
@RequiredArgsConstructor
public class PlatformDocsController {

    private final DocsFileService docs;

    @GetMapping
    @PreAuthorize("hasAuthority('PLATFORM_DOCS_VIEW')")
    public Map<String, List<JsonNode>> listArticles() {
        return Map.of("articles", docs.listArticles());
    }

    @GetMapping("/{slug}")
    @PreAuthorize("hasAuthority('PLATFORM_DOCS_VIEW')")
    public JsonNode getArticle(@PathVariable String slug) {
        return docs.getArticle(slug);
    }

    @PutMapping("/{slug}")
    @PreAuthorize("hasAuthority('PLATFORM_DOCS_MANAGE')")
    public JsonNode saveArticle(@PathVariable String slug,
                                @RequestBody JsonNode request,
                                @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        return docs.putArticle(slug, request, principal.adminId());
    }

    @DeleteMapping("/{slug}")
    @PreAuthorize("hasAuthority('PLATFORM_DOCS_MANAGE')")
    public ResponseEntity<Void> deleteArticle(@PathVariable String slug,
                                              @AuthenticationPrincipal AdminAuthenticatedUser principal) {
        docs.deleteArticle(slug, principal.adminId());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
