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
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CmsMediaService {

    private final CmsMediaRepository mediaRepository;
    private final CmsPageMediaRefRepository mediaRefRepository;
    private final CmsArticleVersionMediaRefRepository articleVersionMediaRefRepository;
    private final AssetValidator validator;
    private final VirusScanner virusScanner;
    private final com.empuci.school_mgt_system.modules.media.storage.AssetStorage storage;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${app.assets.max-file-bytes:10485760}")
    private long maxFileBytes;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public List<CmsMediaDto> listMedia(AdminAuthenticatedUser principal) {
        return mediaRepository.findAll().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public CmsMediaDto getMedia(UUID id, AdminAuthenticatedUser principal) {
        CmsMedia media = mediaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Media not found: " + id));
        return toDto(media);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public CmsMediaDto uploadMedia(MultipartFile file, CmsMediaUploadRequest req, AdminAuthenticatedUser principal) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a file to upload");
        }
        if (file.getSize() > maxFileBytes) {
            throw new IllegalArgumentException("File is larger than " + (maxFileBytes / 1024 / 1024) + " MB");
        }

        byte[] data;
        try {
            data = file.getBytes();
        } catch (Exception e) {
            throw new IllegalArgumentException("The uploaded file could not be read");
        }

        String originalFilename = StringUtils.hasText(file.getOriginalFilename())
                ? file.getOriginalFilename() : "upload";
        AssetValidator.Detected detected = validator.validate(originalFilename, data,
                com.empuci.school_mgt_system.modules.media.enums.AssetCategory.IMAGE, maxFileBytes);
        virusScanner.assertClean(data);

        String storageKey = UUID.randomUUID().toString() + "/" + UUID.randomUUID();
        storage.store(storageKey, data);

        String sha256;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            sha256 = hex(digest.digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }

        boolean publishImmediately = Boolean.TRUE.equals(req.publishImmediately());

        CmsMedia media = new CmsMedia();
        media.setStorageKey(storageKey);
        media.setOriginalFilename(detected.safeFileName());
        media.setContentType(detected.contentType());
        media.setSizeBytes((long) data.length);
        media.setSha256(sha256);
        media.setAltText(req.altText());
        media.setCaption(req.caption());
        media.setUploadedBy(principal.adminId());
        media.setIsPublished(publishImmediately);
        media.setCreatedAt(OffsetDateTime.now());
        mediaRepository.saveAndFlush(media);

        log.info("Media uploaded {} by {}", storageKey, principal.email());
        return toDto(media);
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void deleteMedia(UUID id, AdminAuthenticatedUser principal) {
        CmsMedia media = mediaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Media not found: " + id));

        long pageRefCount = mediaRefRepository.countByMediaStorageKey(media.getStorageKey());
        if (pageRefCount > 0) {
            throw new ConflictException(
                    "Media '" + media.getOriginalFilename() + "' is referenced by " + pageRefCount
                            + " page(s). Remove it from all pages before deleting."
            );
        }

        if (articleVersionMediaRefRepository.existsByMediaStorageKey(media.getStorageKey())) {
            throw new ConflictException(
                    "Media '" + media.getOriginalFilename() + "' is referenced by article revision(s). "
                            + "Remove it from all article revisions before deleting."
            );
        }

        mediaRepository.delete(media);
        mediaRepository.flush();
        storage.delete(media.getStorageKey());
        log.info("Media {} deleted by {}", id, principal.email());
    }

    @Transactional(transactionManager = "adminTransactionManager")
    public void togglePublish(UUID id, boolean publish, AdminAuthenticatedUser principal) {
        CmsMedia media = mediaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Media not found: " + id));
        media.setIsPublished(publish);
        mediaRepository.saveAndFlush(media);
        log.info("Media {} published={} by {}", id, publish, principal.email());
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public CmsMediaDto getPublishedMedia(String storageKey) {
        CmsMedia media = mediaRepository.findByStorageKey(storageKey)
                .filter(CmsMedia::getIsPublished)
                .orElseThrow(() -> new ResourceNotFoundException("Media not found: " + storageKey));
        return toDto(media);
    }

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public byte[] mediaBytes(String storageKey) {
        CmsMedia media = mediaRepository.findByStorageKey(storageKey)
                .orElseThrow(() -> new ResourceNotFoundException("Media not found: " + storageKey));
        if (!media.getIsPublished()) {
            throw new ResourceNotFoundException("Media not found: " + storageKey);
        }
        return storage.read(media.getStorageKey());
    }

    // ------------------------------------------------------------------
    // Mapping
    // ------------------------------------------------------------------

    private CmsMediaDto toDto(CmsMedia m) {
        return new CmsMediaDto(
                m.getId(),
                m.getStorageKey(),
                m.getOriginalFilename(),
                m.getContentType(),
                m.getSizeBytes(),
                m.getSha256(),
                m.getAltText(),
                m.getCaption(),
                m.getUploadedBy(),
                m.getIsPublished(),
                m.getCreatedAt() != null ? m.getCreatedAt().toString() : null,
                "/api/v1/public/website/media/" + m.getStorageKey()
        );
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
