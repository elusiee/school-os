package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsNavItemDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsNavItemUpsertRequest;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsNavItem;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsNavItemRepository;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CmsNavServiceTest {

    private final CmsNavItemRepository navRepository = mock(CmsNavItemRepository.class);
    private final CmsNavService service = new CmsNavService(navRepository);

    private final AdminAuthenticatedUser principal = new AdminAuthenticatedUser(
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
            "admin@school.test"
    );

    @Test
    void listVisibleNavReturnsSortedVisibleItems() {
        CmsNavItem home = new CmsNavItem();
        home.setId(UUID.randomUUID());
        home.setLabel("Home");
        home.setOrderIdx(0);
        home.setVisible(true);

        CmsNavItem about = new CmsNavItem();
        about.setId(UUID.randomUUID());
        about.setLabel("About");
        about.setOrderIdx(1);
        about.setVisible(true);

        CmsNavItem hidden = new CmsNavItem();
        hidden.setId(UUID.randomUUID());
        hidden.setLabel("Hidden");
        hidden.setOrderIdx(2);
        hidden.setVisible(false);

        when(navRepository.findByVisible(true)).thenReturn(List.of(home, about));

        List<CmsNavItemDto> dtos = service.listVisibleNav();

        assertThat(dtos).hasSize(2);
        assertThat(dtos.get(0).label()).isEqualTo("Home");
        assertThat(dtos.get(1).label()).isEqualTo("About");
    }

    @Test
    void createNavItemStoresDefaults() {
        CmsNavItem saved = new CmsNavItem();
        saved.setId(UUID.randomUUID());
        saved.setLabel("Contact");
        saved.setUrl("/contact");
        saved.setTarget("INTERNAL");
        saved.setOrderIdx(0);
        saved.setParentId(null);
        saved.setVisible(true);
        when(navRepository.saveAndFlush(any(CmsNavItem.class))).thenReturn(saved);

        CmsNavItemUpsertRequest req = new CmsNavItemUpsertRequest(
                "Contact", "/contact", null, null, null, null);
        CmsNavItemDto dto = service.createNavItem(req, principal);

        assertThat(dto.label()).isEqualTo("Contact");
        assertThat(dto.target()).isEqualTo("INTERNAL");
        assertThat(dto.visible()).isTrue();
        assertThat(dto.orderIdx()).isEqualTo(0);
    }

    @Test
    void deleteNavItemThrowsWhenNotFound() {
        when(navRepository.existsById(UUID.randomUUID())).thenReturn(false);

        assertThatThrownBy(() -> service.deleteNavItem(UUID.randomUUID(), principal))
                .isInstanceOf(com.empuci.school_mgt_system.common.exception.ResourceNotFoundException.class);
    }
}