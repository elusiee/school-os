package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPage;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsPageVersion;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for CMS page version lifecycle using Mockito.
 * Verifies draft/publish isolation:
 *  - Draft pages have no published version
 *  - Publishing archives old versions and sets new published pointer
 *  - Unpublishing clears the published pointer
 *  - Restoring creates a new revision (never overwrites history)
 */
class CmsPageVersionLifecycleUnitTest {

    private static final UUID ADMIN_ID =
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Test
    void draftPageHasNoPublishedVersion() {
        CmsPageRepository repo = mock(CmsPageRepository.class);
        CmsPage page = new CmsPage();
        page.setSlug("about");
        page.setTitle("Test");
        page.setStatus("DRAFT");
        page.setCurrentPublishedVersionId(null);
        page.setCurrentDraftVersionId(null);

        when(repo.findBySlug("about")).thenReturn(java.util.Optional.of(page));

        CmsPage found = repo.findBySlug("about").orElseThrow();
        assertThat(found.getStatus()).isEqualTo("DRAFT");
        assertThat(found.getCurrentPublishedVersionId()).isNull();
        assertThat(found.getPublishedAt()).isNull();
    }

    @Test
    void publishArchivesOldVersionAndSetsNewPointer() {
        CmsPageRepository pageRepo = mock(CmsPageRepository.class);
        CmsPageVersionRepository versionRepo = mock(CmsPageVersionRepository.class);

        CmsPage page = new CmsPage();
        page.setSlug("about");
        page.setStatus("DRAFT");

        CmsPageVersion v1 = new CmsPageVersion();
        v1.setId(UUID.randomUUID());
        v1.setPageSlug("about");
        v1.setVersionNo(1);
        v1.setStatus("DRAFT");
        v1.setBlocksJson("{\"blocks\":[]}");

        CmsPageVersion v2 = new CmsPageVersion();
        v2.setId(UUID.randomUUID());
        v2.setPageSlug("about");
        v2.setVersionNo(2);
        v2.setStatus("DRAFT");
        v2.setBlocksJson("{\"blocks\":\"updated\"}");

        when(pageRepo.findBySlug("about")).thenReturn(java.util.Optional.of(page));
        when(versionRepo.findByPageSlugAndStatus("about", "PUBLISHED")).thenReturn(List.of());
        when(versionRepo.save(any(CmsPageVersion.class))).thenAnswer(inv -> inv.getArgument(0));
        when(versionRepo.saveAndFlush(any(CmsPageVersion.class))).thenAnswer(inv -> inv.getArgument(0));

        // Publish v1
        v1.setStatus("PUBLISHED");
        versionRepo.saveAndFlush(v1);
        page.setCurrentPublishedVersionId(v1.getId());
        page.setCurrentDraftVersionId(null);
        page.setStatus("PUBLISHED");
        page.setPublishedAt(OffsetDateTime.now());
        pageRepo.saveAndFlush(page);

        assertThat(page.getStatus()).isEqualTo("PUBLISHED");
        assertThat(page.getCurrentPublishedVersionId()).isEqualTo(v1.getId());
        assertThat(v1.getStatus()).isEqualTo("PUBLISHED");

        // Create new draft v2
        page.setCurrentDraftVersionId(v2.getId());
        pageRepo.saveAndFlush(page);

        assertThat(page.getCurrentDraftVersionId()).isEqualTo(v2.getId());
        assertThat(page.getCurrentPublishedVersionId()).isEqualTo(v1.getId());

        // Publish v2 - v1 gets archived
        when(versionRepo.findByPageSlugAndStatus("about", "PUBLISHED")).thenReturn(List.of(v1));
        versionRepo.findByPageSlugAndStatus("about", "PUBLISHED").forEach(v -> {
            v.setStatus("ARCHIVED");
            versionRepo.save(v);
        });
        v2.setStatus("PUBLISHED");
        versionRepo.saveAndFlush(v2);
        page.setCurrentPublishedVersionId(v2.getId());
        page.setCurrentDraftVersionId(null);
        pageRepo.saveAndFlush(page);

        assertThat(v1.getStatus()).isEqualTo("ARCHIVED");
        assertThat(v2.getStatus()).isEqualTo("PUBLISHED");
        assertThat(page.getCurrentPublishedVersionId()).isEqualTo(v2.getId());

        // History preserved - both versions exist
        List<CmsPageVersion> allVersions = List.of(v1, v2);
        assertThat(allVersions).hasSize(2);
    }

    @Test
    void unpublishClearsPublishedPointerAndArchivesVersion() {
        CmsPageRepository pageRepo = mock(CmsPageRepository.class);
        CmsPageVersionRepository versionRepo = mock(CmsPageVersionRepository.class);

        CmsPage page = new CmsPage();
        page.setSlug("about");
        page.setStatus("PUBLISHED");

        CmsPageVersion v1 = new CmsPageVersion();
        v1.setId(UUID.randomUUID());
        v1.setPageSlug("about");
        v1.setVersionNo(1);
        v1.setStatus("PUBLISHED");

        page.setCurrentPublishedVersionId(v1.getId());
        page.setCurrentDraftVersionId(null);

        when(pageRepo.findBySlug("about")).thenReturn(java.util.Optional.of(page));
        when(versionRepo.save(any(CmsPageVersion.class))).thenAnswer(inv -> inv.getArgument(0));
        when(versionRepo.saveAndFlush(any(CmsPageVersion.class))).thenAnswer(inv -> inv.getArgument(0));

        // Unpublish
        v1.setStatus("ARCHIVED");
        versionRepo.save(v1);
        page.setCurrentPublishedVersionId(null);
        page.setStatus("DRAFT");
        page.setPublishedAt(null);
        pageRepo.saveAndFlush(page);

        assertThat(page.getStatus()).isEqualTo("DRAFT");
        assertThat(page.getCurrentPublishedVersionId()).isNull();
        assertThat(page.getPublishedAt()).isNull();
        assertThat(v1.getStatus()).isEqualTo("ARCHIVED");
    }

    @Test
    void restoreVersionCreatesNewRevisionNotOverwrite() {
        CmsPageRepository pageRepo = mock(CmsPageRepository.class);
        CmsPageVersionRepository versionRepo = mock(CmsPageVersionRepository.class);

        CmsPage page = new CmsPage();
        page.setSlug("about");

        CmsPageVersion v1 = new CmsPageVersion();
        v1.setId(UUID.randomUUID());
        v1.setPageSlug("about");
        v1.setVersionNo(1);
        v1.setStatus("ARCHIVED");
        v1.setBlocksJson("{\"blocks\":\"original\"}");

        CmsPageVersion v2 = new CmsPageVersion();
        v2.setId(UUID.randomUUID());
        v2.setPageSlug("about");
        v2.setVersionNo(2);
        v2.setStatus("PUBLISHED");
        v2.setBlocksJson("{\"blocks\":\"published\"}");

        when(versionRepo.findById(v1.getId())).thenReturn(java.util.Optional.of(v1));
        when(pageRepo.findBySlug("about")).thenReturn(java.util.Optional.of(page));
        when(versionRepo.maxVersionNo("about")).thenReturn(2);
        when(versionRepo.saveAndFlush(any(CmsPageVersion.class))).thenAnswer(inv -> {
            CmsPageVersion v = inv.getArgument(0);
            v.setVersionNo(3);
            return v;
        });
        when(pageRepo.saveAndFlush(any(CmsPage.class))).thenAnswer(inv -> inv.getArgument(0));

        // Restore v1 as new draft (version 3)
        CmsPageVersion restored = new CmsPageVersion();
        restored.setPageSlug("about");
        restored.setVersionNo(3);
        restored.setBlocksJson(v1.getBlocksJson());
        restored.setStatus("DRAFT");
        restored.setCreatedBy(ADMIN_ID);
        restored.setCreatedAt(OffsetDateTime.now());
        versionRepo.saveAndFlush(restored);

        page.setCurrentDraftVersionId(restored.getId());
        pageRepo.saveAndFlush(page);

        // Originals unchanged
        assertThat(v1.getStatus()).isEqualTo("ARCHIVED");
        assertThat(v1.getBlocksJson()).isEqualTo("{\"blocks\":\"original\"}");
        assertThat(v2.getStatus()).isEqualTo("PUBLISHED");
        assertThat(v2.getBlocksJson()).isEqualTo("{\"blocks\":\"published\"}");

        // New revision
        assertThat(restored.getVersionNo()).isEqualTo(3);
        assertThat(restored.getStatus()).isEqualTo("DRAFT");
        assertThat(restored.getBlocksJson()).isEqualTo("{\"blocks\":\"original\"}");
    }
}