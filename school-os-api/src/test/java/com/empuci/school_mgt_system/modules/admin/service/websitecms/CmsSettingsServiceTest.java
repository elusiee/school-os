package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsSettingsDto;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsSettings;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsSettingsRepository;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CmsSettingsServiceTest {

    private final CmsSettingsRepository repository = mock(CmsSettingsRepository.class);
    private final CmsSettingsService service = new CmsSettingsService(repository);

    private final AdminAuthenticatedUser principal = new AdminAuthenticatedUser(
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
            "admin@school.test"
    );

    @Test
    void upsertSettingCreatesAndUpdates() {
        when(repository.findById("site.title")).thenReturn(Optional.empty());
        when(repository.saveAndFlush(any(CmsSettings.class))).thenAnswer(inv -> {
            CmsSettings s = inv.getArgument(0);
            s.setKey("site.title");
            return s;
        });

        CmsSettingsDto dto = service.upsertSetting("site.title", Map.of("en", "My School"), principal);

        assertThat(dto.key()).isEqualTo("site.title");
        verify(repository).saveAndFlush(any(CmsSettings.class));
    }

    @Test
    void getSettingThrowsWhenNotFound() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getSetting("missing", principal))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteSettingThrowsWhenNotFound() {
        when(repository.existsById("missing")).thenReturn(false);

        assertThatThrownBy(() -> service.deleteSetting("missing", principal))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}