package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPreloaderRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPreloaderResponse;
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

class PlatformPreloaderServiceTest {

    private final PlatformSettingRepository repository = mock(PlatformSettingRepository.class);
    private final PlatformPreloaderService service = new PlatformPreloaderService(repository);

    @Test
    void missingSettingReturnsSchoolOsDefaults() {
        when(repository.findById(PlatformPreloaderService.KEY_PLATFORM_PRELOADER)).thenReturn(Optional.empty());

        PlatformPreloaderResponse response = service.getPreloader();

        assertThat(response).isEqualTo(PlatformPreloaderService.DEFAULT_PRELOADER);
        assertThat(response.enabled()).isTrue();
        assertThat(response.name()).isEqualTo("School OS");
    }

    @Test
    void malformedJsonFallsBackToDefaults() {
        when(repository.findById(PlatformPreloaderService.KEY_PLATFORM_PRELOADER)).thenReturn(Optional.of(
                PlatformSetting.builder()
                        .settingKey(PlatformPreloaderService.KEY_PLATFORM_PRELOADER)
                        .settingValue("{ invalid json")
                        .build()));

        assertThat(service.getPreloader()).isEqualTo(PlatformPreloaderService.DEFAULT_PRELOADER);
    }

    @Test
    void updateSupportsTurningOffAndCustomizingNameAndStyle() {
        when(repository.findById(PlatformPreloaderService.KEY_PLATFORM_PRELOADER)).thenReturn(Optional.empty());

        PlatformPreloaderResponse updated = service.updatePreloader(new PlatformPreloaderRequest(
                false,
                "  EduSphere\u0007   Cloud  ",
                "  Loading   campus tools ",
                "pulse",
                false,
                false,
                "#0F766E"
        ));

        assertThat(updated.enabled()).isFalse();
        assertThat(updated.name()).isEqualTo("EduSphere Cloud");
        assertThat(updated.tagline()).isEqualTo("Loading campus tools");
        assertThat(updated.variant()).isEqualTo("PULSE");
        assertThat(updated.showProgressBar()).isFalse();
        assertThat(updated.transitionOnRouteChange()).isFalse();
        assertThat(updated.accentColor()).isEqualTo("#0F766E");

        ArgumentCaptor<PlatformSetting> captor = ArgumentCaptor.forClass(PlatformSetting.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getSettingKey()).isEqualTo(PlatformPreloaderService.KEY_PLATFORM_PRELOADER);
        assertThat(Boolean.FALSE.equals(captor.getValue().getIsSensitive())).isTrue();
    }

    @Test
    void updateRejectsInvalidVariantColorOrBlankName() {
        when(repository.findById(PlatformPreloaderService.KEY_PLATFORM_PRELOADER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updatePreloader(new PlatformPreloaderRequest(
                true, "   ", null, "RING", true, true, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name");

        assertThatThrownBy(() -> service.updatePreloader(new PlatformPreloaderRequest(
                true, "School OS", null, "SPINNER_3D", true, true, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("variant");

        assertThatThrownBy(() -> service.updatePreloader(new PlatformPreloaderRequest(
                true, "School OS", null, "RING", true, true, "not-a-hex")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("accentColor");

        verify(repository, never()).save(any());
    }
}
