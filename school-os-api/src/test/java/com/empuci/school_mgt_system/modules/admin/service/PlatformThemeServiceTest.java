package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformThemeRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformThemeResponse;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformSetting;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformSettingRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlatformThemeServiceTest {

    private final PlatformSettingRepository repository = mock(PlatformSettingRepository.class);
    private final PlatformThemeService service = new PlatformThemeService(repository);

    @Test
    void missingSettingReturnsFrozenDefaults() {
        when(repository.findById(PlatformThemeService.KEY_PLATFORM_THEME)).thenReturn(Optional.empty());

        assertThat(service.getTheme()).isEqualTo(PlatformThemeService.DEFAULT_THEME);
    }

    @Test
    void malformedStoredJsonFallsBackToDefaults() {
        when(repository.findById(PlatformThemeService.KEY_PLATFORM_THEME)).thenReturn(Optional.of(
                PlatformSetting.builder()
                        .settingKey(PlatformThemeService.KEY_PLATFORM_THEME)
                        .settingValue("{ not: valid json")
                        .build()));

        PlatformThemeResponse theme = service.getTheme();

        assertThat(theme).isEqualTo(PlatformThemeService.DEFAULT_THEME);
    }

    @Test
    void updateRejectsInvalidColorsAndFontsWithoutPersisting() {
        when(repository.findById(PlatformThemeService.KEY_PLATFORM_THEME)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateTheme(new PlatformThemeRequest(
                "School OS", "not-a-color", "#f59e0b", "#10b981", "#F4FAF9", "#fff", "Inter")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("primaryColor");
        assertThatThrownBy(() -> service.updateTheme(new PlatformThemeRequest(
                "School OS", "#039C88", "#f59e0b", "#10b981", "#F4FAF9", "#fff", "Comic Sans")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fontFamily");

        verify(repository, never()).save(any());
    }

    @Test
    void updateSanitizesNameAndPersistsNonSensitiveJson() {
        when(repository.findById(PlatformThemeService.KEY_PLATFORM_THEME)).thenReturn(Optional.empty());

        PlatformThemeResponse updated = service.updateTheme(new PlatformThemeRequest(
                "  Sunrise\07   Academy  ", "#ABC", "#f59e0b", "#10b981", "#F4FAF9", "#ffffff", "Inter"));

        assertThat(updated.productName()).isEqualTo("Sunrise Academy");
        assertThat(updated.primaryColor()).isEqualTo("#ABC");

        ArgumentCaptor<PlatformSetting> captor = ArgumentCaptor.forClass(PlatformSetting.class);
        verify(repository).save(captor.capture());
        PlatformSetting saved = captor.getValue();
        assertThat(saved.getSettingKey()).isEqualTo(PlatformThemeService.KEY_PLATFORM_THEME);
        assertThat(Boolean.FALSE.equals(saved.getIsSensitive())).isTrue();
        assertThat(saved.getSettingValue()).contains("Sunrise Academy").contains("#ABC");
    }
}
