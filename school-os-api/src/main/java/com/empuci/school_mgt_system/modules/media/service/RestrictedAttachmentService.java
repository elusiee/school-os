package com.empuci.school_mgt_system.modules.media.service;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.entity.RestrictedAttachment;
import com.empuci.school_mgt_system.modules.media.entity.RestrictedAttachmentAccessLog;
import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;
import com.empuci.school_mgt_system.modules.media.enums.RestrictedAttachmentDomain;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.repository.RestrictedAttachmentAccessLogRepository;
import com.empuci.school_mgt_system.modules.media.repository.RestrictedAttachmentRepository;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/**
 * Storage and ACL gateway for sensitive attachments (welfare, dietary, driver credentials,
 * vehicle documents, incidents). Physically isolated from {@code assets} so general
 * {@code ASSET_VIEW} permissions can never list, view, download or delete these files (ADR-05).
 */
@Service
@RequiredArgsConstructor
public class RestrictedAttachmentService {

    public record RestrictedContent(String fileName, String contentType, byte[] bytes, String sha256) {}

    public record RestrictedMetadata(
            UUID id,
            RestrictedAttachmentDomain domain,
            String ownerEntityType,
            UUID ownerEntityId,
            UUID branchId,
            String originalFilename,
            String contentType,
            long sizeBytes,
            Instant retentionUntil,
            Instant createdAt
    ) {}

    private final RestrictedAttachmentRepository attachmentRepository;
    private final RestrictedAttachmentAccessLogRepository accessLogRepository;
    private final AssetRepository assetRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityHelper;
    private final AssetStorage storage;
    private final AssetValidator validator;
    private final VirusScanner virusScanner;
    private final PlanEntitlementService planEntitlementService;

    @Value("${app.assets.max-file-bytes:10485760}")
    private long maxFileBytes;

    @Value("${app.assets.max-total-bytes-per-organization:1073741824}")
    private long maxTotalBytes;

    @Transactional(transactionManager = "schoolTransactionManager")
    public RestrictedMetadata upload(
            MultipartFile file,
            RestrictedAttachmentDomain domain,
            String ownerEntityType,
            UUID ownerEntityId,
            UUID branchId,
            Instant retentionUntil
    ) {
        AuthenticatedUser actor = requireActiveUser();
        UUID orgId = actor.organizationId();
        requirePermission(actor.userId(), orgId, branchId, domain.defaultManagePermission(), null);
        if (branchId != null && !branchRepository.existsByIdAndOrganizationId(branchId, orgId)) {
            throw new ResourceNotFoundException("Branch not found in organisation");
        }
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a file to upload");
        }
        byte[] data = readBytes(file);
        AssetValidator.Detected detected =
                validator.validate(file.getOriginalFilename(), data, AssetCategory.DOCUMENT, maxFileBytes);
        virusScanner.assertClean(data);

        long effectiveLimit = maxTotalBytes;
        var planLimitMb = planEntitlementService.limit(orgId, PlanEntitlementService.STORAGE_LIMIT_MB);
        if (planLimitMb.isPresent()) {
            effectiveLimit = Math.min(effectiveLimit, planLimitMb.get() * 1024L * 1024L);
        }
        long used = assetRepository.totalBytesForOrganization(orgId)
                + attachmentRepository.totalActiveBytesForOrganization(orgId);
        if (used + data.length > effectiveLimit) {
            throw new ConflictException("Your school's storage limit has been reached.");
        }

        String storageKey = "restricted/" + orgId + "/" + domain.name().toLowerCase() + "/" + UUID.randomUUID();
        storage.store(storageKey, data);
        deleteBlobUnlessCommitted(storageKey);

        RestrictedAttachment saved = attachmentRepository.saveAndFlush(RestrictedAttachment.builder()
                .organizationId(orgId)
                .branchId(branchId)
                .domain(domain)
                .ownerEntityType(ownerEntityType.trim().toUpperCase())
                .ownerEntityId(ownerEntityId)
                .storageKey(storageKey)
                .originalFilename(detected.safeFileName())
                .contentType(detected.contentType())
                .sizeBytes(data.length)
                .sha256(sha256(data))
                .requiredPermission(domain.defaultViewPermission())
                .uploadedBy(actor.userId())
                .retentionUntil(retentionUntil)
                .build());

        logAccess(orgId, branchId, saved.getId(), actor.userId(),
                RestrictedAttachmentAccessLog.Action.UPLOAD, RestrictedAttachmentAccessLog.Outcome.ALLOWED);
        return toMetadata(saved);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public List<RestrictedMetadata> listForOwner(
            RestrictedAttachmentDomain domain,
            String ownerEntityType,
            UUID ownerEntityId,
            UUID branchId
    ) {
        AuthenticatedUser actor = requireActiveUser();
        requirePermission(actor.userId(), actor.organizationId(), branchId, domain.defaultViewPermission(), null);
        return attachmentRepository
                .findByOrganizationIdAndDomainAndOwnerEntityTypeAndOwnerEntityIdAndDeletedAtIsNullOrderByCreatedAtDesc(
                        actor.organizationId(), domain, ownerEntityType.trim().toUpperCase(), ownerEntityId)
                .stream()
                .filter(a -> branchId == null || a.getBranchId() == null || branchId.equals(a.getBranchId()))
                .map(a -> {
                    logAccess(actor.organizationId(), a.getBranchId(), a.getId(), actor.userId(),
                            RestrictedAttachmentAccessLog.Action.VIEW_META,
                            RestrictedAttachmentAccessLog.Outcome.ALLOWED);
                    return toMetadata(a);
                })
                .toList();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public RestrictedContent download(UUID attachmentId, RestrictedAttachmentDomain expectedDomain, UUID branchId) {
        AuthenticatedUser actor = requireActiveUser();
        UUID orgId = actor.organizationId();
        RestrictedAttachment attachment = attachmentRepository
                .findByIdAndOrganizationIdAndDeletedAtIsNull(attachmentId, orgId)
                .filter(a -> a.getDomain() == expectedDomain)
                .filter(a -> branchId == null || a.getBranchId() == null || branchId.equals(a.getBranchId()))
                .orElseThrow(() -> new ResourceNotFoundException("Attachment not found"));

        if (!authorizationService.hasPermission(
                actor.userId(), orgId, attachment.getBranchId(), attachment.getRequiredPermission())) {
            logAccess(orgId, attachment.getBranchId(), attachment.getId(), actor.userId(),
                    RestrictedAttachmentAccessLog.Action.DENIED,
                    RestrictedAttachmentAccessLog.Outcome.DENIED);
            throw new AccessDeniedException("You do not have permission to access this restricted attachment");
        }

        byte[] bytes = storage.read(attachment.getStorageKey());
        logAccess(orgId, attachment.getBranchId(), attachment.getId(), actor.userId(),
                RestrictedAttachmentAccessLog.Action.DOWNLOAD, RestrictedAttachmentAccessLog.Outcome.ALLOWED);
        return new RestrictedContent(
                attachment.getOriginalFilename(),
                attachment.getContentType(),
                bytes,
                attachment.getSha256()
        );
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public void softDelete(UUID attachmentId, RestrictedAttachmentDomain expectedDomain, UUID branchId) {
        AuthenticatedUser actor = requireActiveUser();
        UUID orgId = actor.organizationId();
        RestrictedAttachment attachment = attachmentRepository
                .findByIdAndOrganizationIdAndDeletedAtIsNull(attachmentId, orgId)
                .filter(a -> a.getDomain() == expectedDomain)
                .filter(a -> branchId == null || a.getBranchId() == null || branchId.equals(a.getBranchId()))
                .orElseThrow(() -> new ResourceNotFoundException("Attachment not found"));

        requirePermission(actor.userId(), orgId, attachment.getBranchId(),
                expectedDomain.defaultManagePermission(), attachment.getId());

        attachment.setDeletedAt(Instant.now());
        attachment.setDeletedBy(actor.userId());
        attachmentRepository.saveAndFlush(attachment);
        logAccess(orgId, attachment.getBranchId(), attachment.getId(), actor.userId(),
                RestrictedAttachmentAccessLog.Action.DELETE, RestrictedAttachmentAccessLog.Outcome.ALLOWED);
    }

    private void requirePermission(UUID userId, UUID orgId, UUID branchId, String permission, UUID attachmentId) {
        if (!authorizationService.hasPermission(userId, orgId, branchId, permission)) {
            if (attachmentId != null) {
                logAccess(orgId, branchId, attachmentId, userId,
                        RestrictedAttachmentAccessLog.Action.DENIED,
                        RestrictedAttachmentAccessLog.Outcome.DENIED);
            }
            throw new AccessDeniedException("Missing required restricted permission: " + permission);
        }
    }

    private AuthenticatedUser requireActiveUser() {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        if (user == null || user.userId() == null || user.organizationId() == null) {
            throw new AccessDeniedException("Authentication is required");
        }
        boolean active = userRepository.findByIdAndOrganizationId(user.userId(), user.organizationId())
                .map(u -> Boolean.TRUE.equals(u.getIsActive()) && !Boolean.TRUE.equals(u.getIsArchived()))
                .orElse(false);
        if (!active) {
            throw new AccessDeniedException("User account is inactive");
        }
        return user;
    }

    private void logAccess(UUID orgId, UUID branchId, UUID attachmentId, UUID actorUserId,
                           RestrictedAttachmentAccessLog.Action action,
                           RestrictedAttachmentAccessLog.Outcome outcome) {
        String ip = null;
        String ua = null;
        var attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes servletAttrs) {
            var req = servletAttrs.getRequest();
            ip = req.getRemoteAddr();
            ua = req.getHeader("User-Agent");
            if (ua != null) {
                ua = ua.replaceAll("[\\r\\n\\p{Cntrl}]", " ").trim();
                if (ua.length() > 512) ua = ua.substring(0, 512);
            }
        }
        accessLogRepository.saveAndFlush(RestrictedAttachmentAccessLog.builder()
                .organizationId(orgId)
                .branchId(branchId)
                .attachmentId(attachmentId)
                .actorUserId(actorUserId)
                .action(action)
                .outcome(outcome)
                .requestIp(ip)
                .userAgent(ua)
                .build());
    }

    private void deleteBlobUnlessCommitted(String key) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        storage.delete(key);
                    }
                }
            });
        }
    }

    private static byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("The uploaded file could not be read");
        }
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static RestrictedMetadata toMetadata(RestrictedAttachment a) {
        return new RestrictedMetadata(
                a.getId(), a.getDomain(), a.getOwnerEntityType(), a.getOwnerEntityId(),
                a.getBranchId(), a.getOriginalFilename(), a.getContentType(), a.getSizeBytes(),
                a.getRetentionUntil(), a.getCreatedAt()
        );
    }
}
