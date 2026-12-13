package com.empuci.school_mgt_system.modules.admin.repository.websitecms;

import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsNavItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CmsNavItemRepository extends JpaRepository<CmsNavItem, UUID>, JpaSpecificationExecutor<CmsNavItem> {

    List<CmsNavItem> findByVisible(boolean visible);

    List<CmsNavItem> findByParentIdIsNullOrderByOrderIdxAsc();

    List<CmsNavItem> findByParentIdOrderByOrderIdxAsc(UUID parentId);

    Optional<CmsNavItem> findById(UUID id);

    boolean existsById(UUID id);
}
