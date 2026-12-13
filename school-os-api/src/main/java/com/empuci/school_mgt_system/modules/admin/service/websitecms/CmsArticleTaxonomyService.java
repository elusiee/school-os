package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsArticleCategoryUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsArticleTagUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsArticleTaxonomyDto;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleCategory;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsArticleTag;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleCategoryMapRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleCategoryRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleTagMapRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleTagRepository;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CmsArticleTaxonomyService {

    private final CmsArticleCategoryRepository categoryRepository;
    private final CmsArticleTagRepository tagRepository;
    private final CmsArticleCategoryMapRepository categoryMapRepository;
    private final CmsArticleTagMapRepository tagMapRepository;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsArticleTaxonomyDto> listCategories() {
        return categoryRepository.findAll().stream().map(c -> new CmsArticleTaxonomyDto(c.getId(), c.getName(), c.getSlug())).toList();
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleTaxonomyDto createCategory(CmsArticleCategoryUpsertRequest req, AdminAuthenticatedUser principal) {
        String slug = normalizeSlug(req.slug(), req.name());
        if (categoryRepository.existsBySlug(slug)) throw new ConflictException("Category slug already exists");
        CmsArticleCategory c = new CmsArticleCategory();
        c.setName(requireName(req.name()));
        c.setSlug(slug);
        c.setDescription(trimToNull(req.description()));
        c.setIsActive(req.isActive() != null ? req.isActive() : true);
        c.setCreatedBy(principal.adminId());
        c.setUpdatedBy(principal.adminId());
        categoryRepository.saveAndFlush(c);
        return new CmsArticleTaxonomyDto(c.getId(), c.getName(), c.getSlug());
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleTaxonomyDto updateCategory(UUID id, CmsArticleCategoryUpsertRequest req, AdminAuthenticatedUser principal) {
        CmsArticleCategory c = categoryRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Category not found: " + id));
        String slug = normalizeSlug(req.slug(), req.name() != null ? req.name() : c.getName());
        categoryRepository.findBySlug(slug).filter(other -> !other.getId().equals(id)).ifPresent(other -> { throw new ConflictException("Category slug already exists"); });
        if (StringUtils.hasText(req.name())) c.setName(req.name().trim());
        c.setSlug(slug);
        if (req.description() != null) c.setDescription(trimToNull(req.description()));
        if (req.isActive() != null) c.setIsActive(req.isActive());
        c.setUpdatedBy(principal.adminId());
        categoryRepository.saveAndFlush(c);
        return new CmsArticleTaxonomyDto(c.getId(), c.getName(), c.getSlug());
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void deleteCategory(UUID id) {
        categoryRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Category not found: " + id));
        if (categoryMapRepository.existsByCategoryId(id)) {
            throw new ConflictException("Category is referenced by an active draft and cannot be deleted");
        }
        categoryRepository.deleteById(id);
        categoryRepository.flush();
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsArticleTaxonomyDto> listTags() {
        return tagRepository.findAll().stream().map(t -> new CmsArticleTaxonomyDto(t.getId(), t.getName(), t.getSlug())).toList();
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleTaxonomyDto createTag(CmsArticleTagUpsertRequest req, AdminAuthenticatedUser principal) {
        String slug = normalizeSlug(req.slug(), req.name());
        if (tagRepository.existsBySlug(slug)) throw new ConflictException("Tag slug already exists");
        CmsArticleTag t = new CmsArticleTag();
        t.setName(requireName(req.name()));
        t.setSlug(slug);
        t.setIsActive(req.isActive() != null ? req.isActive() : true);
        t.setCreatedBy(principal.adminId());
        t.setUpdatedBy(principal.adminId());
        tagRepository.saveAndFlush(t);
        return new CmsArticleTaxonomyDto(t.getId(), t.getName(), t.getSlug());
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsArticleTaxonomyDto updateTag(UUID id, CmsArticleTagUpsertRequest req, AdminAuthenticatedUser principal) {
        CmsArticleTag t = tagRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Tag not found: " + id));
        String slug = normalizeSlug(req.slug(), req.name() != null ? req.name() : t.getName());
        tagRepository.findBySlug(slug).filter(other -> !other.getId().equals(id)).ifPresent(other -> { throw new ConflictException("Tag slug already exists"); });
        if (StringUtils.hasText(req.name())) t.setName(req.name().trim());
        t.setSlug(slug);
        if (req.isActive() != null) t.setIsActive(req.isActive());
        t.setUpdatedBy(principal.adminId());
        tagRepository.saveAndFlush(t);
        return new CmsArticleTaxonomyDto(t.getId(), t.getName(), t.getSlug());
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void deleteTag(UUID id) {
        tagRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Tag not found: " + id));
        if (tagMapRepository.existsByTagId(id)) {
            throw new ConflictException("Tag is referenced by an active draft and cannot be deleted");
        }
        tagRepository.deleteById(id);
        tagRepository.flush();
    }

    private String requireName(String name) {
        if (!StringUtils.hasText(name)) throw new IllegalArgumentException("Name is required");
        return name.trim();
    }

    private String normalizeSlug(String slug, String fallbackName) {
        String base = StringUtils.hasText(slug) ? slug : fallbackName;
        if (!StringUtils.hasText(base)) throw new IllegalArgumentException("Slug is required");
        String s = base.trim().toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (!s.matches("^[a-z0-9]+(?:-[a-z0-9]+)*$")) throw new IllegalArgumentException("Invalid slug format");
        return s;
    }

    private static String trimToNull(String s) { return StringUtils.hasText(s) ? s.trim() : null; }
}
