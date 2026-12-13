package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsNavItemDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsNavItemUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsNavItem;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsNavItemRepository;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CmsNavService {

    private final CmsNavItemRepository navRepository;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsNavItemDto> listNav(AdminAuthenticatedUser principal) {
        return navRepository.findAll().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsNavItemDto> listVisibleNav() {
        return navRepository.findByVisible(true).stream()
                .sorted(java.util.Comparator.comparingInt(CmsNavItem::getOrderIdx))
                .map(this::toDto)
                .toList();
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsNavItemDto createNavItem(CmsNavItemUpsertRequest req, AdminAuthenticatedUser principal) {
        CmsNavItem item = new CmsNavItem();
        item.setLabel(req.label());
        item.setUrl(req.url());
        item.setTarget(req.target() != null ? req.target() : "INTERNAL");
        item.setOrderIdx(req.orderIdx() != null ? req.orderIdx() : 0);
        item.setParentId(req.parentId());
        item.setVisible(req.visible() != null ? req.visible() : true);
        CmsNavItem saved = navRepository.saveAndFlush(item);
        log.info("Nav item {} created by {}", saved.getId(), principal.email());
        return toDto(saved);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsNavItemDto updateNavItem(UUID id, CmsNavItemUpsertRequest req, AdminAuthenticatedUser principal) {
        CmsNavItem item = navRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Nav item not found: " + id));
        if (req.label() != null) item.setLabel(req.label());
        if (req.url() != null) item.setUrl(req.url());
        if (req.target() != null) item.setTarget(req.target());
        if (req.orderIdx() != null) item.setOrderIdx(req.orderIdx());
        if (req.parentId() != null) item.setParentId(req.parentId());
        if (req.visible() != null) item.setVisible(req.visible());
        CmsNavItem saved = navRepository.saveAndFlush(item);
        log.info("Nav item {} updated by {}", id, principal.email());
        return toDto(saved);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void deleteNavItem(UUID id, AdminAuthenticatedUser principal) {
        if (!navRepository.existsById(id)) {
            throw new ResourceNotFoundException("Nav item not found: " + id);
        }
        navRepository.deleteById(id);
        log.info("Nav item {} deleted by {}", id, principal.email());
    }

    // ------------------------------------------------------------------
    // Mapping
    // ------------------------------------------------------------------

    private CmsNavItemDto toDto(CmsNavItem n) {
        return new CmsNavItemDto(
                n.getId(),
                n.getLabel(),
                n.getUrl(),
                n.getTarget(),
                n.getOrderIdx(),
                n.getParentId(),
                n.getVisible()
        );
    }
}
