package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsArticleScheduleRequest;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsArticleSlugConfirmRequest;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsArticleUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.*;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.*;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CmsArticleServiceTest {

    private final CmsArticleRepository articleRepository = mock(CmsArticleRepository.class);
    private final CmsArticleVersionRepository versionRepository = mock(CmsArticleVersionRepository.class);
    private final CmsArticleCategoryRepository categoryRepository = mock(CmsArticleCategoryRepository.class);
    private final CmsArticleTagRepository tagRepository = mock(CmsArticleTagRepository.class);
    private final CmsArticleCategoryMapRepository categoryMapRepository = mock(CmsArticleCategoryMapRepository.class);
    private final CmsArticleTagMapRepository tagMapRepository = mock(CmsArticleTagMapRepository.class);
    private final CmsArticleVersionCategoryRepository versionCategoryRepository = mock(CmsArticleVersionCategoryRepository.class);
    private final CmsArticleVersionTagRepository versionTagRepository = mock(CmsArticleVersionTagRepository.class);
    private final CmsArticleVersionMediaRefRepository versionMediaRefRepository = mock(CmsArticleVersionMediaRefRepository.class);
    private final CmsArticleSlugRegistryRepository slugRegistryRepository = mock(CmsArticleSlugRegistryRepository.class);
    private final CmsArticleScheduleAttemptRepository scheduleAttemptRepository = mock(CmsArticleScheduleAttemptRepository.class);
    private final CmsMediaRepository mediaRepository = mock(CmsMediaRepository.class);

    private final CmsArticleService service = new CmsArticleService(
            articleRepository, versionRepository, categoryRepository, tagRepository,
            categoryMapRepository, tagMapRepository, versionCategoryRepository, versionTagRepository,
            versionMediaRefRepository, slugRegistryRepository, scheduleAttemptRepository, mediaRepository);

    private final AdminAuthenticatedUser principal = new AdminAuthenticatedUser(UUID.randomUUID(), "admin@test.local");

    private ArrayNode blocks() {
        ArrayNode arr = JsonNodeFactory.instance.arrayNode();
        ObjectNode b = arr.addObject();
        b.put("type", "heading");
        b.put("text", "Hello");
        b.put("level", 2);
        return arr;
    }

    private CmsArticleUpsertRequest req(String slug, String title) {
        return new CmsArticleUpsertRequest(slug, title, "excerpt", null, false, "Author", null, null, null, null, null, null, null, true, blocks(), List.of(), List.of(), 0L);
    }

    @Test
    void createArticleCreatesDraftVersionAndSnapshots() {
        when(slugRegistryRepository.findBySlug("my-article")).thenReturn(Optional.empty());
        when(versionRepository.findTopByArticleIdOrderByVersionNoDesc(any())).thenReturn(Optional.empty());
        when(articleRepository.saveAndFlush(any(CmsArticle.class))).thenAnswer(inv -> {
            CmsArticle a = inv.getArgument(0);
            if (a.getId() == null) a.setId(UUID.randomUUID());
            if (a.getRowVersion() == null) a.setRowVersion(0L);
            return a;
        });
        when(versionRepository.saveAndFlush(any(CmsArticleVersion.class))).thenAnswer(inv -> {
            CmsArticleVersion v = inv.getArgument(0);
            if (v.getId() == null) v.setId(UUID.randomUUID());
            return v;
        });

        var dto = service.createArticle(req("my-article", "My Article"), principal);

        assertThat(dto.slug()).isEqualTo("my-article");
        assertThat(dto.status()).isEqualTo("DRAFT");
        verify(versionRepository, atLeastOnce()).saveAndFlush(argThat(v -> v.getVersionNo() == 1 && "DRAFT".equals(v.getStatus())));
        verify(articleRepository, atLeast(2)).saveAndFlush(any(CmsArticle.class));
    }

    @Test
    void updateArticleRequiresRowVersion() {
        CmsArticle article = new CmsArticle();
        article.setId(UUID.randomUUID());
        article.setSlug("my-article");
        article.setStatus("DRAFT");
        article.setRowVersion(2L);
        when(articleRepository.findById(article.getId())).thenReturn(Optional.of(article));

        assertThatThrownBy(() -> service.updateArticle(article.getId(), req("my-article", "Title"), principal))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("modified");
    }

    @Test
    void restoreVersionCreatesNewDraftRevision() {
        UUID articleId = UUID.randomUUID();
        UUID sourceVersionId = UUID.randomUUID();
        CmsArticle article = new CmsArticle(); article.setId(articleId); article.setSlug("a"); article.setStatus("PUBLISHED"); article.setRowVersion(1L);
        CmsArticleVersion source = new CmsArticleVersion(); source.setId(sourceVersionId); source.setArticleId(articleId); source.setVersionNo(1); source.setSlug("a"); source.setTitle("Old"); source.setBlocksJson("[{\"type\":\"heading\",\"text\":\"Hi\",\"level\":2}]"); source.setIsIndexable(true); source.setStatus("PUBLISHED"); source.setFeatured(false); source.setCoverMediaKey(null);
        when(articleRepository.findById(articleId)).thenReturn(Optional.of(article));
        when(versionRepository.findById(sourceVersionId)).thenReturn(Optional.of(source));
        when(versionRepository.findTopByArticleIdOrderByVersionNoDesc(articleId)).thenReturn(Optional.of(source));
        when(versionRepository.saveAndFlush(any(CmsArticleVersion.class))).thenAnswer(inv -> { CmsArticleVersion v = inv.getArgument(0); if (v.getId()==null) v.setId(UUID.randomUUID()); return v; });
        when(articleRepository.saveAndFlush(any(CmsArticle.class))).thenAnswer(inv -> inv.getArgument(0));
        when(versionCategoryRepository.findByArticleVersionIdOrderBySortOrderAsc(sourceVersionId)).thenReturn(List.of());
        when(versionTagRepository.findByArticleVersionIdOrderBySortOrderAsc(sourceVersionId)).thenReturn(List.of());
        when(versionMediaRefRepository.findByArticleVersionId(sourceVersionId)).thenReturn(List.of());

        service.restoreVersion(articleId, sourceVersionId, 1L, principal);

        verify(versionRepository).saveAndFlush(argThat(v -> v.getVersionNo() == 2 && "DRAFT".equals(v.getStatus()) && "Old".equals(v.getTitle())));
    }

    @Test
    void publishNowPromotesDraftAndClearsSchedule() {
        UUID articleId = UUID.randomUUID();
        UUID draftId = UUID.randomUUID();
        CmsArticle article = new CmsArticle(); article.setId(articleId); article.setSlug("a"); article.setStatus("SCHEDULED"); article.setRowVersion(1L); article.setCurrentDraftVersionId(draftId); article.setScheduledVersionId(draftId); article.setScheduledAt(OffsetDateTime.now().plusHours(1));
        CmsArticleVersion draft = new CmsArticleVersion(); draft.setId(draftId); draft.setArticleId(articleId); draft.setVersionNo(2); draft.setSlug("a"); draft.setTitle("T"); draft.setBlocksJson("[]"); draft.setStatus("DRAFT"); draft.setFeatured(false);
        when(articleRepository.findById(articleId)).thenReturn(Optional.of(article));
        when(versionRepository.findById(draftId)).thenReturn(Optional.of(draft));
        when(scheduleAttemptRepository.findByArticleIdAndStatus(articleId, "CLAIMED")).thenReturn(Optional.empty());
        when(slugRegistryRepository.findBySlug("a")).thenReturn(Optional.empty());
        when(slugRegistryRepository.findBySlugAndArticleId("a", articleId)).thenReturn(Optional.empty());
        when(slugRegistryRepository.findByArticleId(articleId)).thenReturn(List.of());
        when(articleRepository.saveAndFlush(any(CmsArticle.class))).thenAnswer(inv -> inv.getArgument(0));
        when(versionRepository.saveAndFlush(any(CmsArticleVersion.class))).thenAnswer(inv -> inv.getArgument(0));
        when(slugRegistryRepository.saveAndFlush(any(CmsArticleSlugRegistry.class))).thenAnswer(inv -> inv.getArgument(0));

        var dto = service.publishNow(articleId, 1L, null, principal);

        assertThat(dto.status()).isEqualTo("PUBLISHED");
        assertThat(article.getScheduledVersionId()).isNull();
        assertThat(article.getCurrentPublishedVersionId()).isEqualTo(draftId);
    }

    @Test
    void hardDeleteRequiresArchivedAndSlugConfirmation() {
        UUID articleId = UUID.randomUUID();
        CmsArticle article = new CmsArticle(); article.setId(articleId); article.setSlug("a"); article.setStatus("PUBLISHED"); article.setRowVersion(1L);
        when(articleRepository.findById(articleId)).thenReturn(Optional.of(article));

        assertThatThrownBy(() -> service.hardDelete(articleId, new CmsArticleSlugConfirmRequest("a", 1L), principal))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("archived");
    }

    @Test
    void publishSelectedRevisionRejectsWrongArticleOrArchived() {
        UUID articleId = UUID.randomUUID();
        UUID otherArticle = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        CmsArticle article = new CmsArticle(); article.setId(articleId); article.setSlug("a"); article.setStatus("DRAFT"); article.setRowVersion(1L);
        CmsArticleVersion v = new CmsArticleVersion(); v.setId(versionId); v.setArticleId(otherArticle); v.setVersionNo(1); v.setSlug("a"); v.setStatus("DRAFT"); v.setBlocksJson("[]"); v.setFeatured(false);
        when(articleRepository.findById(articleId)).thenReturn(Optional.of(article));
        when(versionRepository.findById(versionId)).thenReturn(Optional.of(v));
        when(scheduleAttemptRepository.findByArticleIdAndStatus(articleId, "CLAIMED")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.publishNow(articleId, 1L, versionId, principal))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("belong");

        v.setArticleId(articleId);
        v.setStatus("ARCHIVED");
        assertThatThrownBy(() -> service.publishNow(articleId, 1L, versionId, principal))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Archived");
    }

    @Test
    void publishSelectedOlderDraftRevisionPromotesIt() {
        UUID articleId = UUID.randomUUID();
        UUID currentDraftId = UUID.randomUUID();
        UUID olderDraftId = UUID.randomUUID();
        CmsArticle article = new CmsArticle(); article.setId(articleId); article.setSlug("a"); article.setStatus("DRAFT"); article.setRowVersion(1L); article.setCurrentDraftVersionId(currentDraftId);
        CmsArticleVersion older = new CmsArticleVersion(); older.setId(olderDraftId); older.setArticleId(articleId); older.setVersionNo(1); older.setSlug("old-slug"); older.setTitle("Old"); older.setBlocksJson("[]"); older.setStatus("DRAFT"); older.setFeatured(true); older.setCoverMediaKey(null);
        when(articleRepository.findById(articleId)).thenReturn(Optional.of(article));
        when(versionRepository.findById(olderDraftId)).thenReturn(Optional.of(older));
        when(versionRepository.findById(currentDraftId)).thenReturn(Optional.empty());
        when(scheduleAttemptRepository.findByArticleIdAndStatus(articleId, "CLAIMED")).thenReturn(Optional.empty());
        when(slugRegistryRepository.findBySlug("old-slug")).thenReturn(Optional.empty());
        when(slugRegistryRepository.findBySlugAndArticleId("old-slug", articleId)).thenReturn(Optional.empty());
        when(slugRegistryRepository.findByArticleId(articleId)).thenReturn(List.of());
        when(articleRepository.saveAndFlush(any(CmsArticle.class))).thenAnswer(inv -> inv.getArgument(0));
        when(versionRepository.saveAndFlush(any(CmsArticleVersion.class))).thenAnswer(inv -> inv.getArgument(0));
        when(slugRegistryRepository.saveAndFlush(any(CmsArticleSlugRegistry.class))).thenAnswer(inv -> inv.getArgument(0));

        var dto = service.publishNow(articleId, 1L, olderDraftId, principal);

        assertThat(dto.status()).isEqualTo("PUBLISHED");
        assertThat(article.getCurrentPublishedVersionId()).isEqualTo(olderDraftId);
        assertThat(article.getSlug()).isEqualTo("old-slug");
    }

    @Test
    void createArticleRejectsMissingCoverMediaReference() {
        when(slugRegistryRepository.findBySlug("my-article")).thenReturn(Optional.empty());
        when(mediaRepository.findByStorageKey("missing-key")).thenReturn(Optional.empty());
        CmsArticleUpsertRequest bad = new CmsArticleUpsertRequest("my-article", "My Article", "excerpt", "missing-key", false, "Author", null, null, null, null, null, null, null, true, blocks(), List.of(), List.of(), 0L);

        assertThatThrownBy(() -> service.createArticle(bad, principal))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("media not found");
    }
}
