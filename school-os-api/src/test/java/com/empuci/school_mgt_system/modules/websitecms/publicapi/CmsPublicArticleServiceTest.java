package com.empuci.school_mgt_system.modules.websitecms.publicapi;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.*;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.*;
import com.empuci.school_mgt_system.modules.websitecms.publicapi.dto.PublicArticleDetailDto;
import com.empuci.school_mgt_system.modules.websitecms.publicapi.dto.PublicArticleListResponseDto;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.OffsetDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CmsPublicArticleServiceTest {

    private final CmsArticleRepository articleRepository = mock(CmsArticleRepository.class);
    private final CmsArticleVersionRepository versionRepository = mock(CmsArticleVersionRepository.class);
    private final CmsArticleSlugRegistryRepository slugRegistryRepository = mock(CmsArticleSlugRegistryRepository.class);
    private final CmsArticleVersionCategoryRepository versionCategoryRepository = mock(CmsArticleVersionCategoryRepository.class);
    private final CmsArticleVersionTagRepository versionTagRepository = mock(CmsArticleVersionTagRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private CmsPublicArticleService service;

    @BeforeEach
    void setUp() throws Exception {
        service = new CmsPublicArticleService(articleRepository, versionRepository, slugRegistryRepository,
                versionCategoryRepository, versionTagRepository);
        Field emField = CmsPublicArticleService.class.getDeclaredField("entityManager");
        emField.setAccessible(true);
        emField.set(service, entityManager);
    }

    @Test
    void listArticlesReturnsPublishedSnapshotsOnlyAndMapsFields() {
        UUID articleId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        CmsArticle article = CmsArticle.builder().id(articleId).slug("hello").status("PUBLISHED")
                .currentPublishedVersionId(versionId).publishedAt(OffsetDateTime.parse("2026-05-01T10:00:00Z")).build();
        CmsArticleVersion version = CmsArticleVersion.builder()
                .id(versionId).articleId(articleId).versionNo(2).status("PUBLISHED")
                .title("Hello").slug("hello").excerpt("Ex").blocksJson("[{\"type\":\"text\",\"content\":\"hi\"}]")
                .coverMediaKey("covers/a.png").featured(true).authorName("Jane")
                .seoTitle("SEO").seoMetaDescription("Desc").canonicalUrl("https://example.com/insights/hello")
                .isIndexable(true).ogTitle("OG").ogDescription("OGD").ogImage("og.png")
                .publishedAt(OffsetDateTime.parse("2026-05-01T10:00:00Z"))
                .createdAt(OffsetDateTime.parse("2026-05-01T09:00:00Z")).build();

        @SuppressWarnings("unchecked") TypedQuery<Long> countQ = mock(TypedQuery.class);
        @SuppressWarnings("unchecked") TypedQuery<Object[]> dataQ = mock(TypedQuery.class);
        @SuppressWarnings("unchecked") TypedQuery<CmsArticleVersionCategory> catQ = mock(TypedQuery.class);
        @SuppressWarnings("unchecked") TypedQuery<CmsArticleVersionTag> tagQ = mock(TypedQuery.class);

        when(entityManager.createQuery(startsWith("select count(a.id)"), eq(Long.class))).thenReturn(countQ);
        when(countQ.setParameter(anyString(), any())).thenReturn(countQ);
        when(countQ.getSingleResult()).thenReturn(1L);

        when(entityManager.createQuery(startsWith("select a, v"), eq(Object[].class))).thenReturn(dataQ);
        when(dataQ.setParameter(anyString(), any())).thenReturn(dataQ);
        when(dataQ.setFirstResult(anyInt())).thenReturn(dataQ);
        when(dataQ.setMaxResults(anyInt())).thenReturn(dataQ);
        when(dataQ.getResultList()).thenReturn(List.<Object[]>of(new Object[]{article, version}));

        when(entityManager.createQuery(contains("from CmsArticleVersionCategory"), eq(CmsArticleVersionCategory.class))).thenReturn(catQ);
        when(catQ.setParameter(eq("ids"), any())).thenReturn(catQ);
        when(catQ.getResultList()).thenReturn(List.of(
                CmsArticleVersionCategory.builder().articleVersionId(versionId).categorySlug("news").categoryName("News").sortOrder(0).build()
        ));

        when(entityManager.createQuery(contains("from CmsArticleVersionTag"), eq(CmsArticleVersionTag.class))).thenReturn(tagQ);
        when(tagQ.setParameter(eq("ids"), any())).thenReturn(tagQ);
        when(tagQ.getResultList()).thenReturn(List.of(
                CmsArticleVersionTag.builder().articleVersionId(versionId).tagSlug("schools").tagName("Schools").sortOrder(0).build()
        ));

        PublicArticleListResponseDto res = service.listArticles("hello", "news", "schools", true, 0, 9, "newest");

        assertThat(res.total()).isEqualTo(1);
        assertThat(res.items()).hasSize(1);
        var item = res.items().get(0);
        assertThat(item.slug()).isEqualTo("hello");
        assertThat(item.title()).isEqualTo("Hello");
        assertThat(item.featured()).isTrue();
        assertThat(item.coverMediaKey()).isEqualTo("covers/a.png");
        assertThat(item.authorName()).isEqualTo("Jane");
        assertThat(item.categories()).extracting("slug").containsExactly("news");
        assertThat(item.tags()).extracting("slug").containsExactly("schools");
        assertThat(item.isIndexable()).isTrue();

        // Published-only predicate and filters are applied.
        verify(entityManager).createQuery(contains("a.currentPublishedVersionId is not null"), eq(Long.class));
        verify(countQ).setParameter("category", "news");
        verify(countQ).setParameter("tag", "schools");
        verify(countQ).setParameter("featured", true);
        verify(countQ).setParameter(eq("q"), contains("hello"));
    }

    @Test
    void getPublishedBySlugReturnsPublishedVersionSnapshot() {
        UUID articleId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        when(slugRegistryRepository.findById("hello")).thenReturn(Optional.of(
                CmsArticleSlugRegistry.builder().slug("hello").articleId(articleId).publishedVersionId(versionId).build()));
        when(versionRepository.findById(versionId)).thenReturn(Optional.of(
                CmsArticleVersion.builder().id(versionId).articleId(articleId).versionNo(3).status("PUBLISHED")
                        .title("Hello").slug("hello").excerpt("Ex").blocksJson("[{\"type\":\"text\"}]")
                        .authorName("Jane").isIndexable(true).featured(false)
                        .createdAt(OffsetDateTime.parse("2026-05-01T09:00:00Z")).build()));
        when(articleRepository.findById(articleId)).thenReturn(Optional.of(
                CmsArticle.builder().id(articleId).slug("hello").status("PUBLISHED_SCHEDULED")
                        .currentPublishedVersionId(versionId).scheduledVersionId(UUID.randomUUID())
                        .publishedAt(OffsetDateTime.parse("2026-05-01T10:00:00Z")).build()));

        @SuppressWarnings("unchecked") TypedQuery<CmsArticleVersionCategory> catQ = mock(TypedQuery.class);
        @SuppressWarnings("unchecked") TypedQuery<CmsArticleVersionTag> tagQ = mock(TypedQuery.class);
        when(entityManager.createQuery(contains("from CmsArticleVersionCategory"), eq(CmsArticleVersionCategory.class))).thenReturn(catQ);
        when(catQ.setParameter(eq("ids"), any())).thenReturn(catQ);
        when(catQ.getResultList()).thenReturn(List.of());
        when(entityManager.createQuery(contains("from CmsArticleVersionTag"), eq(CmsArticleVersionTag.class))).thenReturn(tagQ);
        when(tagQ.setParameter(eq("ids"), any())).thenReturn(tagQ);
        when(tagQ.getResultList()).thenReturn(List.of());

        PublicArticleDetailDto dto = service.getPublishedBySlug("hello");

        assertThat(dto.slug()).isEqualTo("hello");
        assertThat(dto.title()).isEqualTo("Hello");
        assertThat(OffsetDateTime.parse(dto.publishedAt())).isEqualTo(OffsetDateTime.parse("2026-05-01T10:00:00Z"));
        assertThat(dto.body().isArray()).isTrue();
    }

    @Test
    void getPublishedBySlugRejectsMissingOrScheduledOnlySlug() {
        when(slugRegistryRepository.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getPublishedBySlug("missing")).isInstanceOf(ResourceNotFoundException.class);

        when(slugRegistryRepository.findById("scheduled-only")).thenReturn(Optional.of(
                CmsArticleSlugRegistry.builder().slug("scheduled-only").articleId(UUID.randomUUID())
                        .publishedVersionId(null).scheduledVersionId(UUID.randomUUID()).build()));
        assertThatThrownBy(() -> service.getPublishedBySlug("scheduled-only")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getPublishedBySlugRejectsWhenRegistryAndArticlePointerDisagree() {
        UUID articleId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        when(slugRegistryRepository.findById("hello")).thenReturn(Optional.of(
                CmsArticleSlugRegistry.builder().slug("hello").articleId(articleId).publishedVersionId(versionId).build()));
        when(versionRepository.findById(versionId)).thenReturn(Optional.of(
                CmsArticleVersion.builder().id(versionId).articleId(articleId).versionNo(1).status("PUBLISHED")
                        .title("Hello").slug("hello").blocksJson("[]").isIndexable(true).featured(false).build()));
        // Article points to a different published version (or none) - must not leak.
        when(articleRepository.findById(articleId)).thenReturn(Optional.of(
                CmsArticle.builder().id(articleId).slug("hello").status("PUBLISHED")
                        .currentPublishedVersionId(UUID.randomUUID()).build()));

        assertThatThrownBy(() -> service.getPublishedBySlug("hello")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void listPublishedTaxonomyUsesPublishedVersionJoins() {
        @SuppressWarnings("unchecked") TypedQuery<Object[]> catQ = mock(TypedQuery.class);
        @SuppressWarnings("unchecked") TypedQuery<Object[]> tagQ = mock(TypedQuery.class);
        when(entityManager.createQuery(contains("CmsArticleVersionCategory"), eq(Object[].class))).thenReturn(catQ);
        when(catQ.getResultList()).thenReturn(List.<Object[]>of(new Object[]{"news", "News"}));
        when(entityManager.createQuery(contains("CmsArticleVersionTag"), eq(Object[].class))).thenReturn(tagQ);
        when(tagQ.getResultList()).thenReturn(List.<Object[]>of(new Object[]{"schools", "Schools"}));

        assertThat(service.listPublishedCategories()).extracting("slug").containsExactly("news");
        assertThat(service.listPublishedTags()).extracting("slug").containsExactly("schools");

        verify(entityManager, atLeastOnce()).createQuery(contains("CmsArticleVersionCategory"), eq(Object[].class));
        verify(entityManager, atLeastOnce()).createQuery(contains("CmsArticleVersionTag"), eq(Object[].class));
    }
}
