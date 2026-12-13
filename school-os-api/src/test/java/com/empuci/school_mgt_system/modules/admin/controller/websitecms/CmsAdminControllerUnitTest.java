package com.empuci.school_mgt_system.modules.admin.controller.websitecms;

import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageVersionDto;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsAuditService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsMediaService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsNavService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsPageService;
import com.empuci.school_mgt_system.modules.admin.service.websitecms.CmsSettingsService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for CMS admin controller behavior.
 * Verifies controller delegation to services and correct DTO mapping.
 * Note: @PreAuthorize enforcement is verified by CmsAdminAuthorizationAnnotationTest
 * (reflection-based) since Spring Security method interception requires a full
 * application context which is not available in this test environment.
 */
class CmsAdminControllerUnitTest {

    private static final UUID ADMIN_ID =
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    private static AdminAuthenticatedUser principal() {
        return new AdminAuthenticatedUser(ADMIN_ID, "admin@school.test");
    }

    @Test
    void createPageDelegatesToServiceAndReturnsDto() throws Exception {
        CmsPageService pageService = mock(CmsPageService.class);
        CmsAuditService auditService = mock(CmsAuditService.class);
        CmsAdminController controller = new CmsAdminController(
                pageService, mock(CmsMediaService.class), mock(CmsNavService.class),
                mock(CmsSettingsService.class), auditService);

        CmsPageDto expected = new CmsPageDto(
                "about", "About Us", "DRAFT", null, null, null, null, null,
                null, true, null, UUID.randomUUID(), null, null, null, null, null);
        when(pageService.createPage(any(CmsPageUpsertRequest.class), eq(principal())))
                .thenReturn(expected);

        CmsPageUpsertRequest req = new CmsPageUpsertRequest(
                "about", "About Us", null, null, null, null, null, null, true,
                objectMapper().readTree("[]"));

        var result = controller.createPage(req, principal());

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(result.getBody()).isEqualTo(expected);
        verify(pageService).createPage(req, principal());
        verify(auditService).log(
                principal(), "CMS_PAGE_CREATE", "cms_page", "about",
                Map.of("slug", "about", "title", "About Us")
        );
    }

    @Test
    void publishPageDelegatesToService() {
        CmsPageService pageService = mock(CmsPageService.class);
        CmsAuditService auditService = mock(CmsAuditService.class);
        CmsAdminController controller = new CmsAdminController(
                pageService, mock(CmsMediaService.class), mock(CmsNavService.class),
                mock(CmsSettingsService.class), auditService);

        var result = controller.publishPage("about", principal());

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        verify(pageService).publishPage("about", principal());
        verify(auditService).log(
                principal(), "CMS_PAGE_PUBLISH", "cms_page", "about",
                Map.of("slug", "about")
        );
    }

    @Test
    void unpublishPageDelegatesToService() {
        CmsPageService pageService = mock(CmsPageService.class);
        CmsAuditService auditService = mock(CmsAuditService.class);
        CmsAdminController controller = new CmsAdminController(
                pageService, mock(CmsMediaService.class), mock(CmsNavService.class),
                mock(CmsSettingsService.class), auditService);

        var result = controller.unpublishPage("about", principal());

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        verify(pageService).unpublishPage("about", principal());
        verify(auditService).log(
                principal(), "CMS_PAGE_UNPUBLISH", "cms_page", "about",
                Map.of("slug", "about")
        );
    }

    @Test
    void archivePageDelegatesToService() {
        CmsPageService pageService = mock(CmsPageService.class);
        CmsAuditService auditService = mock(CmsAuditService.class);
        CmsAdminController controller = new CmsAdminController(
                pageService, mock(CmsMediaService.class), mock(CmsNavService.class),
                mock(CmsSettingsService.class), auditService);

        var result = controller.archivePage("about", principal());

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        verify(pageService).archivePage("about", principal());
        verify(auditService).log(
                principal(), "CMS_PAGE_ARCHIVE", "cms_page", "about",
                Map.of("slug", "about")
        );
    }

    @Test
    void restoreVersionDelegatesToService() {
        CmsPageService pageService = mock(CmsPageService.class);
        CmsAuditService auditService = mock(CmsAuditService.class);
        CmsAdminController controller = new CmsAdminController(
                pageService, mock(CmsMediaService.class), mock(CmsNavService.class),
                mock(CmsSettingsService.class), auditService);

        UUID versionId = UUID.randomUUID();
        var result = controller.restoreVersion("about", versionId, principal());

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        verify(pageService).restoreVersion("about", versionId, principal());
        verify(auditService).log(
                principal(), "CMS_REVISION_RESTORE", "cms_page_version", versionId.toString(),
                Map.of("slug", "about", "versionId", versionId.toString())
        );
    }

    @Test
    void deleteMediaDelegatesToService() {
        CmsMediaService mediaService = mock(CmsMediaService.class);
        CmsAuditService auditService = mock(CmsAuditService.class);
        CmsAdminController controller = new CmsAdminController(
                mock(CmsPageService.class), mediaService, mock(CmsNavService.class),
                mock(CmsSettingsService.class), auditService);

        UUID mediaId = UUID.randomUUID();
        var result = controller.deleteMedia(mediaId, principal());

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        verify(mediaService).deleteMedia(mediaId, principal());
        verify(auditService).log(
                principal(), "CMS_MEDIA_DELETE", "cms_media", mediaId.toString(),
                Map.of("id", mediaId.toString())
        );
    }

    @Test
    void togglePublishDelegatesToService() {
        CmsMediaService mediaService = mock(CmsMediaService.class);
        CmsAuditService auditService = mock(CmsAuditService.class);
        CmsAdminController controller = new CmsAdminController(
                mock(CmsPageService.class), mediaService, mock(CmsNavService.class),
                mock(CmsSettingsService.class), auditService);

        UUID mediaId = UUID.randomUUID();
        var result = controller.togglePublish(mediaId, true, principal());

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        verify(mediaService).togglePublish(mediaId, true, principal());
        verify(auditService).log(
                principal(), "CMS_MEDIA_PUBLISH", "cms_media", mediaId.toString(),
                Map.of("id", mediaId.toString(), "publish", true)
        );
    }

    @Test
    void listPagesReturnsServiceResult() {
        CmsPageService pageService = mock(CmsPageService.class);
        CmsAuditService auditService = mock(CmsAuditService.class);
        CmsAdminController controller = new CmsAdminController(
                pageService, mock(CmsMediaService.class), mock(CmsNavService.class),
                mock(CmsSettingsService.class), auditService);

        List<CmsPageDto> expected = List.of(
                new CmsPageDto("about", "About", "PUBLISHED", null, null, null, null, null,
                        null, true, null, null, null, null, null, null, null));
        when(pageService.listPages(principal())).thenReturn(expected);

        var result = controller.listPages(principal());

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(result.getBody()).isEqualTo(expected);
        verify(pageService).listPages(principal());
    }

    @Test
    void listVersionsReturnsServiceResult() {
        CmsPageService pageService = mock(CmsPageService.class);
        CmsAuditService auditService = mock(CmsAuditService.class);
        CmsAdminController controller = new CmsAdminController(
                pageService, mock(CmsMediaService.class), mock(CmsNavService.class),
                mock(CmsSettingsService.class), auditService);

        List<CmsPageVersionDto> expected = List.of(
                new CmsPageVersionDto(UUID.randomUUID(), 1, "PUBLISHED", null, ADMIN_ID, null));
        when(pageService.listVersions("about", principal())).thenReturn(expected);

        var result = controller.listVersions("about", principal());

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(result.getBody()).isEqualTo(expected);
        verify(pageService).listVersions("about", principal());
    }

    @Test
    void requestMappingIsRelativeCmsPathForAdminPrefix() {
        RequestMapping mapping = CmsAdminController.class.getAnnotation(RequestMapping.class);

        assertThat(mapping).isNotNull();
        assertThat(mapping.value()).containsExactly("/cms");
    }

    @Test
    void createPageDeserializesHeroBlocksAndDelegates() throws Exception {
        CmsPageService pageService = mock(CmsPageService.class);
        CmsAuditService auditService = mock(CmsAuditService.class);
        CmsAdminController controller = new CmsAdminController(
                pageService, mock(CmsMediaService.class), mock(CmsNavService.class),
                mock(CmsSettingsService.class), auditService);

        CmsPageDto expected = new CmsPageDto(
                "about", "About Us", "DRAFT", null, null, null, null, null,
                null, true, null, UUID.randomUUID(), null, null, null,
                null, objectMapper().readTree("[{\"type\":\"hero\",\"heading\":\"Hello\",\"subheading\":\"World\"}]"));
        when(pageService.createPage(any(CmsPageUpsertRequest.class), eq(principal())))
                .thenReturn(expected);

        String json = """
                {
                  "slug": "about",
                  "title": "About Us",
                  "isIndexable": true,
                  "blocks": [
                    { "type": "hero", "heading": "Hello", "subheading": "World" }
                  ]
                }
                """;

        CmsPageUpsertRequest req = objectMapper().readValue(json, CmsPageUpsertRequest.class);

        assertThat(req.blocks()).isNotNull();
        assertThat(req.blocks().isArray()).isTrue();
        assertThat(req.blocks().get(0).get("type").asString()).isEqualTo("hero");
        assertThat(req.blocks().get(0).get("heading").asString()).isEqualTo("Hello");

        var result = controller.createPage(req, principal());

        assertThat(result.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(result.getBody()).isEqualTo(expected);
        verify(pageService).createPage(req, principal());
    }

    private static ObjectMapper objectMapper() {
        return JsonMapper.builder().build();
    }
}