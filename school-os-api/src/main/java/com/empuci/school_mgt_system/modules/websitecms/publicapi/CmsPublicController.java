package com.empuci.school_mgt_system.modules.websitecms.publicapi;

import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsContactRequest;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsMediaDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsNavItemDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsSettingsDto;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsContactService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsMediaService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsNavService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsPageService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsPublishedPageCache;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsSettingsService;
import com.empuci.school_mgt_system.modules.websitecms.publicapi.dto.PublicArticleDetailDto;
import com.empuci.school_mgt_system.modules.websitecms.publicapi.dto.PublicArticleListItemDto;
import com.empuci.school_mgt_system.modules.websitecms.publicapi.dto.PublicArticleListResponseDto;
import com.empuci.school_mgt_system.modules.websitecms.publicapi.dto.PublicArticleTaxonomyDto;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@RestController
@RequestMapping("/api/v1/public/website")
@RequiredArgsConstructor
public class CmsPublicController {

    private static final CacheControl PUBLIC_CACHE = CacheControl.maxAge(Duration.ofMinutes(30))
            .cachePublic();
    private static final CacheControl PRIVATE_CACHE = CacheControl.maxAge(Duration.ofMinutes(5))
            .cachePrivate();

    private final CmsPageService pageService;
    private final CmsPublishedPageCache pageCache;
    private final CmsMediaService mediaService;
    private final CmsNavService navService;
    private final CmsSettingsService settingsService;
    private final CmsContactService contactService;
    private final CmsPublicArticleService publicArticleService;
    private final CmsPublicPlanService publicPlanService;

    @GetMapping("/pages/{slug}")
    public ResponseEntity<CmsPageDto> getPage(@PathVariable String slug) {
        CmsPageDto dto = pageCache.get(slug)
                .orElseGet(() -> {
                    CmsPageDto published = pageService.getPublishedPage(slug);
                    pageCache.put(slug, published);
                    return published;
                });
        return ResponseEntity.ok()
                .cacheControl(PUBLIC_CACHE)
                .body(dto);
    }

    @GetMapping("/pages")
    public ResponseEntity<List<CmsPageDto>> listPages() {
        List<CmsPageDto> pages = pageService.listPublishedPages();
        return ResponseEntity.ok()
                .cacheControl(PUBLIC_CACHE)
                .body(pages);
    }

    @GetMapping("/media/{storageKey:.+}")
    public ResponseEntity<byte[]> getMedia(@PathVariable String storageKey) {
        byte[] bytes = mediaService.mediaBytes(storageKey);
        CmsMediaDto dto = mediaService.getPublishedMedia(storageKey);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(dto.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofHours(24)).cachePublic())
                .body(bytes);
    }

    @GetMapping("/nav")
    public ResponseEntity<List<CmsNavItemDto>> getNav() {
        return ResponseEntity.ok()
                .cacheControl(PUBLIC_CACHE)
                .body(navService.listVisibleNav());
    }

    @GetMapping("/settings")
    public ResponseEntity<Map<String, Object>> getSettings() {
        List<CmsSettingsDto> list = settingsService.listPublicSettings();
        Map<String, Object> out = new java.util.HashMap<>();
        for (CmsSettingsDto s : list) {
            out.put(s.key(), s.value());
        }
        return ResponseEntity.ok()
                .cacheControl(PUBLIC_CACHE)
                .body(out);
    }

    @GetMapping("/articles")
    public ResponseEntity<PublicArticleListResponseDto> listArticles(
            @RequestParam(value = "q", required = false) String q,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "tag", required = false) String tag,
            @RequestParam(value = "featured", required = false) Boolean featured,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "9") int size,
            @RequestParam(value = "sort", required = false) String sort) {
        return ResponseEntity.ok(publicArticleService.listArticles(q, category, tag, featured, page, size, sort));
    }

    @GetMapping("/articles/{slug}")
    public ResponseEntity<PublicArticleDetailDto> getArticle(@PathVariable String slug) {
        return ResponseEntity.ok(publicArticleService.getPublishedBySlug(slug));
    }

    @GetMapping("/article-categories")
    public ResponseEntity<List<PublicArticleTaxonomyDto>> listArticleCategories() {
        return ResponseEntity.ok(publicArticleService.listPublishedCategories());
    }

    @GetMapping("/article-tags")
    public ResponseEntity<List<PublicArticleTaxonomyDto>> listArticleTags() {
        return ResponseEntity.ok(publicArticleService.listPublishedTags());
    }

    @GetMapping("/plans")
    public ResponseEntity<List<com.empuci.school_mgt_system.modules.websitecms.publicapi.dto.PublicPlanDto>> listPlans() {
        return ResponseEntity.ok()
                .cacheControl(PUBLIC_CACHE)
                .body(publicPlanService.listPublicPlans());
    }

    @GetMapping("/sitemap")
    public ResponseEntity<String> getSitemap() {
        try {
            String base = siteBaseUrl();
            StringBuilder xml = new StringBuilder();
            xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
            xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");

            for (CmsPageDto page : pageService.listPublishedPages()) {
                xml.append("  <url>\n");
                xml.append("    <loc>").append(base).append("/pages/").append(escapeXml(page.slug())).append("</loc>\n");
                if (page.publishedAt() != null) {
                    xml.append("    <lastmod>").append(page.publishedAt()).append("</lastmod>\n");
                }
                xml.append("  </url>\n");
            }

            for (PublicArticleListItemDto article : publicArticleService.listArticles(null, null, null, null, 0, 1000, "newest").items()) {
                if (Boolean.FALSE.equals(article.isIndexable())) continue;
                xml.append("  <url>\n");
                xml.append("    <loc>").append(base).append("/insights/").append(escapeXml(article.slug())).append("</loc>\n");
                if (article.publishedAt() != null) {
                    xml.append("    <lastmod>").append(escapeXml(article.publishedAt())).append("</lastmod>\n");
                }
                xml.append("  </url>\n");
            }

            xml.append("</urlset>");
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_XML)
                    .cacheControl(CacheControl.maxAge(5, TimeUnit.MINUTES).cachePublic())
                    .body(xml.toString());
        } catch (Exception e) {
            log.warn("Could not build sitemap: {}", e.getMessage());
            return ResponseEntity.status(503).build();
        }
    }

    @GetMapping("/robots.txt")
    public ResponseEntity<String> getRobots() {
        StringBuilder sb = new StringBuilder();
        sb.append("User-agent: *\n");
        sb.append("Allow: /\n");
        for (CmsPageDto p : pageService.listPublishedPages()) {
            if (!Boolean.TRUE.equals(p.isIndexable())) {
                sb.append("Disallow: /").append(p.slug()).append("\n");
            }
        }
        sb.append("\nSitemap: /api/v1/public/website/sitemap\n");
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_PLAIN)
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .body(sb.toString());
    }

    @PostMapping("/contact")
    public ResponseEntity<CmsContactService.ContactSubmissionResult> contact(
            @RequestBody CmsContactRequest req,
            HttpServletRequest request) {
        String remoteIp = request.getRemoteAddr();
        CmsContactService.ContactSubmissionResult result = contactService.submit(req, remoteIp);
        return ResponseEntity.accepted().body(result);
    }

    @GetMapping("/contact/{outboxId}/status")
    public ResponseEntity<CmsContactService.ContactSubmissionResult> contactStatus(
            @PathVariable UUID outboxId) {
        return ResponseEntity.ok(contactService.getSubmissionStatus(outboxId));
    }

    private String siteBaseUrl() {
        try {
            Object v = settingsService.getSettingValue("site.base_url");
            if (v instanceof String s && !s.isBlank()) return s.replaceAll("/$", "");
            if (v instanceof Map<?, ?> m) {
                Object url = m.get("url");
                if (url instanceof String s && !s.isBlank()) return s.replaceAll("/$", "");
                Object base = m.get("baseUrl");
                if (base instanceof String s && !s.isBlank()) return s.replaceAll("/$", "");
            }
        } catch (Exception ignored) {
        }
        return "https://schoolos.io";
    }

    private static String escapeXml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
