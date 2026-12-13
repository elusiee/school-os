package com.empuci.school_mgt_system.modules.websitecms.publicapi;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticle;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleSlugRegistry;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleVersion;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleVersionCategory;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleVersionTag;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleSlugRegistryRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleVersionCategoryRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleVersionRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleVersionTagRepository;
import com.empuci.school_mgt_system.modules.websitecms.publicapi.dto.PublicArticleDetailDto;
import com.empuci.school_mgt_system.modules.websitecms.publicapi.dto.PublicArticleListItemDto;
import com.empuci.school_mgt_system.modules.websitecms.publicapi.dto.PublicArticleListResponseDto;
import com.empuci.school_mgt_system.modules.websitecms.publicapi.dto.PublicArticleTaxonomyDto;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CmsPublicArticleService {

    private final CmsArticleRepository articleRepository;
    private final CmsArticleVersionRepository versionRepository;
    private final CmsArticleSlugRegistryRepository slugRegistryRepository;
    private final CmsArticleVersionCategoryRepository versionCategoryRepository;
    private final CmsArticleVersionTagRepository versionTagRepository;
    @PersistenceContext(unitName = "admin")
    private EntityManager entityManager;
    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PublicArticleListResponseDto listArticles(String q, String category, String tag, Boolean featured, int page, int size, String sort) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 50);
        String safeSort = normalizeSort(sort);

        StringBuilder where = new StringBuilder(" where a.currentPublishedVersionId is not null ");
        Map<String, Object> params = new HashMap<>();
        if (StringUtils.hasText(category)) {
            where.append(" and exists (select 1 from CmsArticleVersionCategory c where c.articleVersionId = v.id and c.categorySlug = :category) ");
            params.put("category", category.trim());
        }
        if (StringUtils.hasText(tag)) {
            where.append(" and exists (select 1 from CmsArticleVersionTag t where t.articleVersionId = v.id and t.tagSlug = :tag) ");
            params.put("tag", tag.trim());
        }
        if (featured != null) {
            where.append(" and v.featured = :featured ");
            params.put("featured", featured);
        }
        if (StringUtils.hasText(q)) {
            where.append(" and (lower(v.title) like :q or lower(coalesce(v.excerpt,'')) like :q or lower(coalesce(v.authorName,'')) like :q or lower(coalesce(v.seoTitle,'')) like :q or lower(coalesce(v.seoMetaDescription,'')) like :q) ");
            params.put("q", "%" + q.trim().toLowerCase(Locale.ROOT) + "%");
        }

        String base = "from CmsArticle a join CmsArticleVersion v on v.id = a.currentPublishedVersionId " + where;
        String order = switch (safeSort) {
            case "oldest" -> " order by coalesce(a.publishedAt, v.publishedAt, v.createdAt) asc, v.id asc";
            case "title" -> " order by lower(v.title) asc, coalesce(a.publishedAt, v.publishedAt, v.createdAt) desc, v.id asc";
            default -> " order by coalesce(a.publishedAt, v.publishedAt, v.createdAt) desc, v.id desc";
        };

        TypedQuery<Long> countQuery = entityManager.createQuery("select count(a.id) " + base, Long.class);
        params.forEach(countQuery::setParameter);
        long total = countQuery.getSingleResult();

        TypedQuery<Object[]> dataQuery = entityManager.createQuery(
                "select a, v " + base + order, Object[].class);
        params.forEach(dataQuery::setParameter);
        dataQuery.setFirstResult(safePage * safeSize);
        dataQuery.setMaxResults(safeSize);
        List<Object[]> rows = dataQuery.getResultList();

        List<CmsArticle> articles = new ArrayList<>(rows.size());
        List<CmsArticleVersion> versions = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            articles.add((CmsArticle) row[0]);
            versions.add((CmsArticleVersion) row[1]);
        }

        Map<UUID, List<PublicArticleTaxonomyDto>> categoriesByVersion = loadCategories(versions.stream().map(CmsArticleVersion::getId).toList());
        Map<UUID, List<PublicArticleTaxonomyDto>> tagsByVersion = loadTags(versions.stream().map(CmsArticleVersion::getId).toList());

        List<PublicArticleListItemDto> items = new ArrayList<>(rows.size());
        for (int i = 0; i < versions.size(); i++) {
            CmsArticle article = articles.get(i);
            CmsArticleVersion version = versions.get(i);
            items.add(toListItem(article, version, categoriesByVersion, tagsByVersion));
        }

        int totalPages = (int) Math.max(1, (total + safeSize - 1) / safeSize);
        return new PublicArticleListResponseDto(items, total, safePage, safeSize, totalPages);
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PublicArticleDetailDto getPublishedBySlug(String slug) {
        if (!StringUtils.hasText(slug)) throw new ResourceNotFoundException("Article not found");
        CmsArticleSlugRegistry reg = slugRegistryRepository.findById(slug.trim()).orElse(null);
        if (reg == null || reg.getPublishedVersionId() == null) {
            throw new ResourceNotFoundException("Article not found");
        }
        CmsArticleVersion version = versionRepository.findById(reg.getPublishedVersionId()).orElse(null);
        if (version == null || !version.getArticleId().equals(reg.getArticleId())) {
            throw new ResourceNotFoundException("Article not found");
        }
        CmsArticle article = articleRepository.findById(reg.getArticleId()).orElse(null);
        if (article == null || article.getCurrentPublishedVersionId() == null || !article.getCurrentPublishedVersionId().equals(version.getId())) {
            // Registry and article pointer must agree; do not leak state.
            throw new ResourceNotFoundException("Article not found");
        }
        Map<UUID, List<PublicArticleTaxonomyDto>> cats = loadCategories(List.of(version.getId()));
        Map<UUID, List<PublicArticleTaxonomyDto>> tags = loadTags(List.of(version.getId()));
        return toDetail(article, version, cats, tags);
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PublicArticleTaxonomyDto> listPublishedCategories() {
        List<Object[]> rows = entityManager.createQuery(
                "select c.categorySlug, c.categoryName from CmsArticle a join CmsArticleVersion v on v.id = a.currentPublishedVersionId " +
                        "join CmsArticleVersionCategory c on c.articleVersionId = v.id " +
                        "where a.currentPublishedVersionId is not null " +
                        "group by c.categorySlug, c.categoryName order by lower(c.categoryName) asc, c.categorySlug asc", Object[].class)
                .getResultList();
        List<PublicArticleTaxonomyDto> out = new ArrayList<>();
        for (Object[] r : rows) out.add(new PublicArticleTaxonomyDto((String) r[1], (String) r[0]));
        return out;
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<PublicArticleTaxonomyDto> listPublishedTags() {
        List<Object[]> rows = entityManager.createQuery(
                "select t.tagSlug, t.tagName from CmsArticle a join CmsArticleVersion v on v.id = a.currentPublishedVersionId " +
                        "join CmsArticleVersionTag t on t.articleVersionId = v.id " +
                        "where a.currentPublishedVersionId is not null " +
                        "group by t.tagSlug, t.tagName order by lower(t.tagName) asc, t.tagSlug asc", Object[].class)
                .getResultList();
        List<PublicArticleTaxonomyDto> out = new ArrayList<>();
        for (Object[] r : rows) out.add(new PublicArticleTaxonomyDto((String) r[1], (String) r[0]));
        return out;
    }

    private Map<UUID, List<PublicArticleTaxonomyDto>> loadCategories(List<UUID> versionIds) {
        if (versionIds.isEmpty()) return Map.of();
        List<CmsArticleVersionCategory> rows = entityManager.createQuery(
                        "select c from CmsArticleVersionCategory c where c.articleVersionId in :ids order by c.articleVersionId asc, c.sortOrder asc, c.categoryName asc",
                        CmsArticleVersionCategory.class)
                .setParameter("ids", versionIds)
                .getResultList();
        Map<UUID, List<PublicArticleTaxonomyDto>> map = new HashMap<>();
        for (CmsArticleVersionCategory c : rows) {
            map.computeIfAbsent(c.getArticleVersionId(), k -> new ArrayList<>())
                    .add(new PublicArticleTaxonomyDto(c.getCategoryName(), c.getCategorySlug()));
        }
        return map;
    }

    private Map<UUID, List<PublicArticleTaxonomyDto>> loadTags(List<UUID> versionIds) {
        if (versionIds.isEmpty()) return Map.of();
        List<CmsArticleVersionTag> rows = entityManager.createQuery(
                        "select t from CmsArticleVersionTag t where t.articleVersionId in :ids order by t.articleVersionId asc, t.sortOrder asc, t.tagName asc",
                        CmsArticleVersionTag.class)
                .setParameter("ids", versionIds)
                .getResultList();
        Map<UUID, List<PublicArticleTaxonomyDto>> map = new HashMap<>();
        for (CmsArticleVersionTag t : rows) {
            map.computeIfAbsent(t.getArticleVersionId(), k -> new ArrayList<>())
                    .add(new PublicArticleTaxonomyDto(t.getTagName(), t.getTagSlug()));
        }
        return map;
    }

    private PublicArticleListItemDto toListItem(CmsArticle article, CmsArticleVersion version,
                                                Map<UUID, List<PublicArticleTaxonomyDto>> cats,
                                                Map<UUID, List<PublicArticleTaxonomyDto>> tags) {
        String publishedAt = article.getPublishedAt() != null ? article.getPublishedAt().toString()
                : version.getPublishedAt() != null ? version.getPublishedAt().toString() : null;
        return new PublicArticleListItemDto(
                version.getSlug(),
                version.getTitle(),
                version.getExcerpt(),
                version.getCoverMediaKey(),
                version.getAuthorName(),
                publishedAt,
                Boolean.TRUE.equals(version.getFeatured()),
                cats.getOrDefault(version.getId(), List.of()),
                tags.getOrDefault(version.getId(), List.of()),
                version.getSeoTitle(),
                version.getSeoMetaDescription(),
                version.getCanonicalUrl(),
                version.getIsIndexable()
        );
    }

    private PublicArticleDetailDto toDetail(CmsArticle article, CmsArticleVersion version,
                                            Map<UUID, List<PublicArticleTaxonomyDto>> cats,
                                            Map<UUID, List<PublicArticleTaxonomyDto>> tags) {
        String publishedAt = article.getPublishedAt() != null ? article.getPublishedAt().toString()
                : version.getPublishedAt() != null ? version.getPublishedAt().toString() : null;
        String updatedAt = version.getPromotedAt() != null ? version.getPromotedAt().toString()
                : version.getCreatedAt() != null ? version.getCreatedAt().toString() : null;
        return new PublicArticleDetailDto(
                version.getSlug(),
                version.getTitle(),
                version.getExcerpt(),
                version.getCoverMediaKey(),
                version.getAuthorName(),
                publishedAt,
                updatedAt,
                Boolean.TRUE.equals(version.getFeatured()),
                cats.getOrDefault(version.getId(), List.of()),
                tags.getOrDefault(version.getId(), List.of()),
                version.getSeoTitle(),
                version.getSeoMetaDescription(),
                version.getCanonicalUrl(),
                version.getIsIndexable(),
                version.getOgTitle(),
                version.getOgDescription(),
                version.getOgImage(),
                readBlocks(version.getBlocksJson())
        );
    }

    private JsonNode readBlocks(String json) {
        try {
            return objectMapper.readTree(json == null || json.isBlank() ? "[]" : json);
        } catch (Exception e) {
            return objectMapper.createArrayNode();
        }
    }

    private String normalizeSort(String sort) {
        if (!StringUtils.hasText(sort)) return "newest";
        return switch (sort.trim().toLowerCase(Locale.ROOT)) {
            case "oldest", "published_asc" -> "oldest";
            case "title", "title_asc" -> "title";
            default -> "newest";
        };
    }
}
