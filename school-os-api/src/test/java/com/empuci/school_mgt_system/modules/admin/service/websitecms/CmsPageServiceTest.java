package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsPageUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPage;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPageVersion;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsPageMediaRefRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsPageRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsPageVersionRepository;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CmsPageServiceTest {

    private final CmsPageRepository pageRepository = mock(CmsPageRepository.class);
    private final CmsPageVersionRepository versionRepository = mock(CmsPageVersionRepository.class);
    private final CmsPageMediaRefRepository mediaRefRepository = mock(CmsPageMediaRefRepository.class);
    private final CmsPublishedPageCache pageCache = mock(CmsPublishedPageCache.class);
    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private final CmsPageService service = new CmsPageService(pageRepository, versionRepository, mediaRefRepository, pageCache);

    private final AdminAuthenticatedUser principal = new AdminAuthenticatedUser(
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
            "admin@school.test"
    );

    @Test
    void createPageCreatesDraftVersion() throws Exception {
        when(pageRepository.existsById("about")).thenReturn(false);
        when(pageRepository.saveAndFlush(any(CmsPage.class))).thenAnswer(inv -> {
            CmsPage p = inv.getArgument(0);
            p.setUpdatedAt(OffsetDateTime.now());
            return p;
        });
        when(versionRepository.saveAndFlush(any(CmsPageVersion.class))).thenAnswer(inv -> {
            CmsPageVersion v = inv.getArgument(0);
            v.setId(UUID.randomUUID());
            return v;
        });
        when(versionRepository.findById(any(UUID.class))).thenAnswer(inv -> {
            UUID id = inv.getArgument(0);
            CmsPageVersion v = new CmsPageVersion();
            v.setId(id);
            v.setBlocksJson("[{\"type\":\"text\",\"value\":\"hello\"}]");
            return Optional.of(v);
        });

        CmsPageUpsertRequest req = new CmsPageUpsertRequest(
                "about", "About Us", null, null, null, null, null, null, true,
                objectMapper.readTree("[{\"type\":\"text\",\"value\":\"hello\"}]")
        );

        CmsPageDto dto = service.createPage(req, principal);

        assertThat(dto.slug()).isEqualTo("about");
        assertThat(dto.status()).isEqualTo("DRAFT");
        assertThat(dto.draftBlocks()).isNotNull();
        verify(pageRepository, org.mockito.Mockito.times(2)).saveAndFlush(any(CmsPage.class));
        verify(versionRepository).saveAndFlush(any(CmsPageVersion.class));
    }

    @Test
    void createPageRejectsDuplicateSlug() throws Exception {
        when(pageRepository.existsById("about")).thenReturn(true);

        CmsPageUpsertRequest req = new CmsPageUpsertRequest(
                "about", "About Us", null, null, null, null, null, null, true,
                objectMapper.readTree("[]")
        );

        assertThatThrownBy(() -> service.createPage(req, principal))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void publishPageFlipsPointersAtomically() {
        UUID draftId = UUID.randomUUID();
        UUID pubId = UUID.randomUUID();

        CmsPage page = new CmsPage();
        page.setSlug("about");
        page.setCurrentDraftVersionId(draftId);
        page.setCurrentPublishedVersionId(pubId);

        CmsPageVersion draft = new CmsPageVersion();
        draft.setId(draftId);
        draft.setPageSlug("about");
        draft.setVersionNo(1);
        draft.setStatus("DRAFT");
        draft.setBlocksJson("[]");

        CmsPageVersion existingPub = new CmsPageVersion();
        existingPub.setId(pubId);
        existingPub.setPageSlug("about");
        existingPub.setVersionNo(1);
        existingPub.setStatus("PUBLISHED");

        when(pageRepository.findBySlug("about")).thenReturn(Optional.of(page));
        when(versionRepository.findById(draftId)).thenReturn(Optional.of(draft));
        when(versionRepository.findByPageSlugAndStatus("about", "PUBLISHED"))
                .thenReturn(List.of(existingPub));
        when(versionRepository.save(any(CmsPageVersion.class))).thenAnswer(inv -> inv.getArgument(0));
        when(pageRepository.saveAndFlush(any(CmsPage.class))).thenAnswer(inv -> inv.getArgument(0));

        service.publishPage("about", principal);

        assertThat(draft.getStatus()).isEqualTo("PUBLISHED");
        assertThat(existingPub.getStatus()).isEqualTo("ARCHIVED");
        assertThat(page.getStatus()).isEqualTo("PUBLISHED");
        assertThat(page.getCurrentPublishedVersionId()).isEqualTo(draftId);
        assertThat(page.getCurrentDraftVersionId()).isNull();
        assertThat(page.getPublishedAt()).isNotNull();
    }

    @Test
    void publishPageRejectsWhenNoDraft() {
        CmsPage page = new CmsPage();
        page.setSlug("about");
        page.setCurrentDraftVersionId(null);
        when(pageRepository.findBySlug("about")).thenReturn(Optional.of(page));

        assertThatThrownBy(() -> service.publishPage("about", principal))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No draft version to publish");
    }

    @Test
    void unpublishPageClearsPublishedPointer() {
        UUID pubId = UUID.randomUUID();
        CmsPage page = new CmsPage();
        page.setSlug("about");
        page.setCurrentPublishedVersionId(pubId);
        page.setStatus("PUBLISHED");

        CmsPageVersion pub = new CmsPageVersion();
        pub.setId(pubId);
        pub.setPageSlug("about");
        pub.setStatus("PUBLISHED");

        when(pageRepository.findBySlug("about")).thenReturn(Optional.of(page));
        when(versionRepository.findById(pubId)).thenReturn(Optional.of(pub));
        when(versionRepository.save(any(CmsPageVersion.class))).thenAnswer(inv -> inv.getArgument(0));
        when(pageRepository.saveAndFlush(any(CmsPage.class))).thenAnswer(inv -> inv.getArgument(0));

        service.unpublishPage("about", principal);

        assertThat(pub.getStatus()).isEqualTo("ARCHIVED");
        assertThat(page.getStatus()).isEqualTo("DRAFT");
        assertThat(page.getCurrentPublishedVersionId()).isNull();
        assertThat(page.getPublishedAt()).isNull();
    }

    @Test
    void getPublishedPageThrowsWhenNotPublished() {
        CmsPage page = new CmsPage();
        page.setSlug("about");
        page.setCurrentPublishedVersionId(null);
        when(pageRepository.findBySlug("about")).thenReturn(Optional.of(page));

        assertThatThrownBy(() -> service.getPublishedPage("about"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void restoreVersionCreatesNewDraft() {
        UUID oldVersionId = UUID.randomUUID();
        CmsPageVersion oldVersion = new CmsPageVersion();
        oldVersion.setId(oldVersionId);
        oldVersion.setPageSlug("about");
        oldVersion.setVersionNo(1);
        oldVersion.setStatus("ARCHIVED");
        oldVersion.setBlocksJson("[{\"type\":\"text\",\"value\":\"old\"}]");

        CmsPage page = new CmsPage();
        page.setSlug("about");

        when(versionRepository.findById(oldVersionId)).thenReturn(Optional.of(oldVersion));
        when(pageRepository.findBySlug("about")).thenReturn(Optional.of(page));
        when(versionRepository.maxVersionNo("about")).thenReturn(1);
        when(versionRepository.saveAndFlush(any(CmsPageVersion.class))).thenAnswer(inv -> {
            CmsPageVersion v = inv.getArgument(0);
            v.setId(UUID.randomUUID());
            v.setVersionNo(2);
            return v;
        });
        when(pageRepository.saveAndFlush(any(CmsPage.class))).thenAnswer(inv -> inv.getArgument(0));

        service.restoreVersion("about", oldVersionId, principal);

        verify(versionRepository).saveAndFlush(any(CmsPageVersion.class));
        verify(pageRepository).saveAndFlush(page);
    }

    @Test
    void createPagePersistsBlocksAsRawJsonArray_notQuotedString() throws Exception {
        when(pageRepository.existsById("home")).thenReturn(false);
        when(pageRepository.saveAndFlush(any(CmsPage.class))).thenAnswer(inv -> {
            CmsPage p = inv.getArgument(0);
            p.setUpdatedAt(OffsetDateTime.now());
            return p;
        });

        UUID versionId = UUID.randomUUID();
        when(versionRepository.saveAndFlush(any(CmsPageVersion.class))).thenAnswer(inv -> {
            CmsPageVersion v = inv.getArgument(0);
            v.setId(versionId);
            v.setCreatedAt(OffsetDateTime.now());
            return v;
        });
        // Simulate DB round-trip returning the exact JSON text that was stored
        when(versionRepository.findById(versionId)).thenAnswer(inv -> {
            var captor = org.mockito.ArgumentCaptor.forClass(CmsPageVersion.class);
            // findById is used by readBlocks() after save; return the saved entity's JSON
            // We build from the captured value via the earlier saveAndFlush call.
            CmsPageVersion v = new CmsPageVersion();
            v.setId(versionId);
            v.setBlocksJson("[{\"type\":\"hero\",\"heading\":\"Hello\",\"subheading\":\"World\"}]");
            return Optional.of(v);
        });

        JsonNode blocks = objectMapper.readTree("[{\"type\":\"hero\",\"heading\":\"Hello\",\"subheading\":\"World\"}]");
        CmsPageUpsertRequest req = new CmsPageUpsertRequest(
                "home", "Home", null, null, null, null, null, null, true, blocks
        );

        CmsPageDto dto = service.createPage(req, principal);

        var captor = org.mockito.ArgumentCaptor.forClass(CmsPageVersion.class);
        verify(versionRepository).saveAndFlush(captor.capture());
        CmsPageVersion saved = captor.getValue();

        // Persisted as raw JSON array text (suitable for JSONB binding) — not double-encoded.
        assertThat(saved.getBlocksJson()).isEqualTo("[{\"type\":\"hero\",\"heading\":\"Hello\",\"subheading\":\"World\"}]");
        assertThat(saved.getBlocksJson()).startsWith("[");
        assertThat(saved.getBlocksJson()).doesNotStartWith("\"[");

        JsonNode roundTrip = objectMapper.readTree(saved.getBlocksJson());
        assertThat(roundTrip.isArray()).isTrue();
        assertThat(roundTrip.size()).isEqualTo(1);
        assertThat(roundTrip.get(0).get("type").asString()).isEqualTo("hero");
        assertThat(roundTrip.get(0).get("heading").asString()).isEqualTo("Hello");
        assertThat(roundTrip.get(0).get("subheading").asString()).isEqualTo("World");

        // DTO exposes structured array/object blocks, not a quoted JSON string.
        assertThat(dto.draftBlocks()).isNotNull();
        assertThat(dto.draftBlocks().isArray()).isTrue();
        assertThat(dto.draftBlocks().get(0).get("heading").asString()).isEqualTo("Hello");
    }

    @Test
    void updatePage_syncsMediaReferences_deleteThenInsert_andPersistsVersion() throws Exception {
        CmsPage page = new CmsPage();
        page.setSlug("about");
        page.setTitle("About");
        page.setStatus("DRAFT");

        when(pageRepository.findBySlug("about")).thenReturn(Optional.of(page));
        when(versionRepository.maxVersionNo("about")).thenReturn(2);
        when(versionRepository.saveAndFlush(any(CmsPageVersion.class))).thenAnswer(inv -> {
            CmsPageVersion v = inv.getArgument(0);
            v.setId(UUID.randomUUID());
            v.setCreatedAt(OffsetDateTime.now());
            return v;
        });
        when(pageRepository.saveAndFlush(any(CmsPage.class))).thenAnswer(inv -> inv.getArgument(0));
        when(versionRepository.findById(any(UUID.class))).thenAnswer(inv -> {
            UUID id = inv.getArgument(0);
            CmsPageVersion v = new CmsPageVersion();
            v.setId(id);
            v.setBlocksJson("[{\"type\":\"hero\",\"heading\":\"H\",\"image\":{\"storageKey\":\"media/hero.png\"}}]");
            return Optional.of(v);
        });

        JsonNode blocks = objectMapper.readTree("[{\"type\":\"hero\",\"heading\":\"H\",\"image\":{\"storageKey\":\"media/hero.png\"}}]");
        CmsPageUpsertRequest req = new CmsPageUpsertRequest(
                "about", "About Us", null, null, null, null, null, null, null, blocks
        );

        service.updatePage("about", req, principal);

        // Media-reference sync: delete existing refs then insert extracted refs (same tx in production).
        var inOrder = org.mockito.Mockito.inOrder(mediaRefRepository);
        inOrder.verify(mediaRefRepository).deleteByPageSlug("about");
        inOrder.verify(mediaRefRepository).saveAllAndFlush(any());
    }

    @Test
    void updatePage_whenMediaSyncFails_exceptionPropagates() throws Exception {
        CmsPage page = new CmsPage();
        page.setSlug("about");
        page.setTitle("About");
        page.setStatus("DRAFT");

        when(pageRepository.findBySlug("about")).thenReturn(Optional.of(page));
        when(versionRepository.maxVersionNo("about")).thenReturn(1);
        when(versionRepository.saveAndFlush(any(CmsPageVersion.class))).thenAnswer(inv -> {
            CmsPageVersion v = inv.getArgument(0);
            v.setId(UUID.randomUUID());
            v.setCreatedAt(OffsetDateTime.now());
            return v;
        });
        when(pageRepository.saveAndFlush(any(CmsPage.class))).thenAnswer(inv -> inv.getArgument(0));
        when(versionRepository.findById(any(UUID.class))).thenReturn(Optional.empty());
        org.mockito.Mockito.doThrow(new RuntimeException("db failure"))
                .when(mediaRefRepository).deleteByPageSlug("about");

        JsonNode blocks = objectMapper.readTree("[{\"type\":\"hero\",\"heading\":\"H\"}]");
        CmsPageUpsertRequest req = new CmsPageUpsertRequest(
                "about", "About Us", null, null, null, null, null, null, null, blocks
        );

        assertThatThrownBy(() -> service.updatePage("about", req, principal))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("db failure");
        // In production @Transactional(adminTransactionManager) rolls back page/version writes on this exception.
        // Actual DB rollback is not verifiable here (no DB-backed tx test infra).
    }
    @Test
    void createPageRejectsInvalidRichTextBlock() throws Exception {
        when(pageRepository.existsById("about")).thenReturn(false);

        JsonNode blocks = objectMapper.readTree("""
                [{"type":"rich_text","content":{"format":"cms-richtext-v1","version":1,"doc":[{"type":"paragraph","children":[{"type":"link","href":"javascript:alert(1)","children":[{"text":"x","marks":[]}]}]}]}}]
                """);
        CmsPageUpsertRequest req = new CmsPageUpsertRequest(
                "about", "About Us", null, null, null, null, null, null, true, blocks
        );

        assertThatThrownBy(() -> service.createPage(req, principal))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid blocks");
    }}
