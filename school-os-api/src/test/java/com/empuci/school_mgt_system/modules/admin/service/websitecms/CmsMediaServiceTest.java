package com.empuci.school_mgt_system.modules.admin.service.websitecms;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsMediaDto;
import com.empuci.school_mgt_system.modules.admin.dto.websitecms.CmsMediaUploadRequest;
import com.empuci.school_mgt_system.modules.admin.entity.websitecms.CmsMedia;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsArticleVersionMediaRefRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsMediaRepository;
import com.empuci.school_mgt_system.modules.admin.repository.websitecms.CmsPageMediaRefRepository;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.media.service.AssetValidator;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Field;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CmsMediaServiceTest {

    private final CmsMediaRepository mediaRepository = mock(CmsMediaRepository.class);
    private final CmsPageMediaRefRepository mediaRefRepository = mock(CmsPageMediaRefRepository.class);
    private final CmsArticleVersionMediaRefRepository articleVersionMediaRefRepository = mock(CmsArticleVersionMediaRefRepository.class);
    private final AssetValidator validator = mock(AssetValidator.class);
    private final VirusScanner virusScanner = mock(VirusScanner.class);
    private final AssetStorage storage = mock(AssetStorage.class);
    private final CmsMediaService service = new CmsMediaService(
            mediaRepository, mediaRefRepository, articleVersionMediaRefRepository, validator, virusScanner, storage);

    private final AdminAuthenticatedUser principal = new AdminAuthenticatedUser(
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"),
            "admin@school.test"
    );

    @BeforeEach
    void setMaxFileSize() throws Exception {
        Field f = CmsMediaService.class.getDeclaredField("maxFileBytes");
        f.setAccessible(true);
        f.setLong(service, 10485760L);
    }

    @Test
    void uploadMediaStoresAndReturnsDto() throws Exception {
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(100L);
        when(file.getOriginalFilename()).thenReturn("logo.png");
        byte[] data = new byte[]{1, 2, 3};
        when(file.getBytes()).thenReturn(data);

        AssetValidator.Detected detected = new AssetValidator.Detected(
                "image/png", "png", "logo.png", true);
        when(validator.validate("logo.png", data,
                com.empuci.school_mgt_system.modules.media.enums.AssetCategory.IMAGE, 10485760L))
                .thenReturn(detected);

        when(mediaRepository.saveAndFlush(any(CmsMedia.class))).thenAnswer(inv -> {
            CmsMedia m = inv.getArgument(0);
            m.setId(UUID.randomUUID());
            return m;
        });

        CmsMediaUploadRequest req = new CmsMediaUploadRequest("My logo", null, false);
        CmsMediaDto dto = service.uploadMedia(file, req, principal);

        assertThat(dto.storageKey()).isNotBlank();
        assertThat(dto.originalFilename()).isEqualTo("logo.png");
        assertThat(dto.contentType()).isEqualTo("image/png");
        assertThat(dto.isPublished()).isFalse();
        verify(virusScanner).assertClean(data);
        verify(storage).store(any(String.class), any(byte[].class));
    }

    @Test
    void uploadMediaRejectsEmptyFile() {
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(true);

        assertThatThrownBy(() -> service.uploadMedia(file, null, principal))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("choose a file");
    }

    @Test
    void getMediaThrowsWhenNotFound() {
        when(mediaRepository.findById(any(UUID.class))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getMedia(UUID.randomUUID(), principal))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteMediaRemovesFileAndRow() {
        UUID id = UUID.randomUUID();
        CmsMedia media = new CmsMedia();
        media.setId(id);
        media.setStorageKey("abc/def");
        when(mediaRepository.findById(id)).thenReturn(Optional.of(media));

        service.deleteMedia(id, principal);

        verify(mediaRepository).delete(media);
        verify(storage).delete("abc/def");
    }

    @Test
    void togglePublishFlipsFlag() {
        UUID id = UUID.randomUUID();
        CmsMedia media = new CmsMedia();
        media.setId(id);
        media.setIsPublished(false);
        when(mediaRepository.findById(id)).thenReturn(Optional.of(media));
        when(mediaRepository.saveAndFlush(media)).thenReturn(media);

        service.togglePublish(id, true, principal);

        assertThat(media.getIsPublished()).isTrue();
    }

    @Test
    void deleteMediaRejectsWhenReferencedByArticleRevision() {
        UUID id = UUID.randomUUID();
        CmsMedia media = new CmsMedia();
        media.setId(id);
        media.setStorageKey("k1");
        media.setOriginalFilename("logo.png");
        when(mediaRepository.findById(id)).thenReturn(Optional.of(media));
        when(mediaRefRepository.countByMediaStorageKey("k1")).thenReturn(0L);
        when(articleVersionMediaRefRepository.existsByMediaStorageKey("k1")).thenReturn(true);

        assertThatThrownBy(() -> service.deleteMedia(id, principal))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("article revision");
    }
}