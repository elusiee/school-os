package com.empuci.school_mgt_system.modules.media.service;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.dto.response.AssetResponse;
import com.empuci.school_mgt_system.modules.media.dto.response.BrandingResponse;
import com.empuci.school_mgt_system.modules.media.dto.response.StorageUsageResponse;
import com.empuci.school_mgt_system.modules.media.dto.response.UploaderResponse;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.entity.OrganizationBranding;
import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;
import com.empuci.school_mgt_system.modules.media.repository.AssetQueryRepository;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.repository.RestrictedAttachmentRepository;
import com.empuci.school_mgt_system.modules.media.repository.OrganizationBrandingRepository;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * School media library.
 *
 * Tenant isolation, in four layers:
 *  1. the TenantInterceptor rejects a token whose school differs from the URL slug;
 *  2. the organization used here ALWAYS comes from the authenticated session, never from the request;
 *  3. every lookup includes the organization id (findByIdAndOrganizationId / the query scope), and a
 *     asset of another school answers "not found", exactly like a missing one;
 *  4. the database itself refuses a logo that points to another school's asset (composite foreign key).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AssetService {

    public static final String PERM_VIEW = "ASSET_VIEW";
    private static final String PERM_UPLOAD = "ASSET_UPLOAD";

    public record AssetContent(String fileName, String contentType, byte[] bytes, String sha256, boolean inlineSafe) {}

    private final AssetRepository assetRepository;
    private final RestrictedAttachmentRepository restrictedAttachmentRepository;
    private final AssetQueryRepository assetQueryRepository;
    private final OrganizationBrandingRepository brandingRepository;
    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityHelper;
    private final AssetStorage storage;
    private final AssetValidator validator;
    private final VirusScanner virusScanner;
    private final PlanEntitlementService planEntitlementService;

    @Value("${app.assets.max-file-bytes:10485760}")
    private long maxFileBytes;

    @Value("${app.assets.max-logo-bytes:2097152}")
    private long maxLogoBytes;

    @Value("${app.assets.max-total-bytes-per-organization:1073741824}")
    private long maxTotalBytes;

    // ------------------------------------------------------------------
    // Upload / read / delete
    // ------------------------------------------------------------------

    @Transactional
    public AssetResponse upload(MultipartFile file, AssetCategory category, String name, UUID requestedBranchId) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        UUID organizationId = user.organizationId();                 // from the session, never the request
        planEntitlementService.assertFeatureAllowed(
                organizationId, PlanEntitlementService.ASSET_UPLOAD, "file uploads");

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a file to upload");
        }
        long limit = category == AssetCategory.LOGO ? maxLogoBytes : maxFileBytes;
        if (file.getSize() > limit) {
            throw new IllegalArgumentException("The file is larger than the allowed "
                    + (limit >= 1024 * 1024 ? (limit / (1024 * 1024)) + " MB" : (limit / 1024) + " KB"));
        }

        UUID branchId = resolveUploadBranch(user, requestedBranchId);

        byte[] data = readBytes(file);
        AssetValidator.Detected detected = validator.validate(file.getOriginalFilename(), data, category, limit);
        virusScanner.assertClean(data);                      // infected -> 400, scanner down -> 503 (if enabled)

        Asset saved = persist(user, data, detected, category, name, branchId);
        return toResponse(saved, organizationId);
    }

    @Transactional
    public AssetResponse uploadQuestionMedia(MultipartFile file, String name, UUID requestedBranchId) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        if (user == null) throw new AccessDeniedException("Authentication is required");
        UUID organizationId = user.organizationId();
        planEntitlementService.assertFeatureAllowed(
                organizationId, PlanEntitlementService.ASSET_UPLOAD, "question media uploads");
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose a file to upload");
        }
        if (file.getSize() > maxFileBytes) {
            throw new IllegalArgumentException("The question media file exceeds the configured upload limit");
        }

        UUID branchId = resolveUploadBranch(user, requestedBranchId);
        byte[] data = readBytes(file);
        AssetValidator.Detected detected =
                validator.validate(file.getOriginalFilename(), data, AssetCategory.QUESTION_MEDIA, maxFileBytes);
        virusScanner.assertClean(data);

        Asset saved = persist(user, data, detected, AssetCategory.QUESTION_MEDIA, name, branchId);
        return toResponse(saved, organizationId);
    }

    @Transactional
    public AssetResponse uploadReportCardImage(MultipartFile file, String name) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        if (user == null) throw new org.springframework.security.access.AccessDeniedException("Authentication is required");
        UUID organizationId = user.organizationId();
        planEntitlementService.assertFeatureAllowed(
                organizationId, PlanEntitlementService.ASSET_UPLOAD, "file uploads");
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Please choose an image to upload");
        long limit = 2L * 1024 * 1024;
        if (file.getSize() > limit) throw new IllegalArgumentException("A report-card signature or stamp must be 2 MB or smaller");
        byte[] data = readBytes(file);
        AssetValidator.Detected detected = validator.validate(file.getOriginalFilename(), data, AssetCategory.IMAGE, limit);
        if (!Set.of("png", "jpg", "jpeg").contains(detected.extension())) {
            throw new IllegalArgumentException("A report-card signature or stamp must be a PNG or JPEG image");
        }
        virusScanner.assertClean(data);
        Asset saved = persist(user, data, detected, AssetCategory.IMAGE,
                name == null || name.isBlank() ? detected.safeFileName() : name, null);
        return toResponse(saved, organizationId);
    }

    /**
     * Keeps a copy of a sheet that was just uploaded to an import endpoint (scores, students) as an
     * IMPORT_FILE asset of the SAME school. No permission check here on purpose: the caller is the
     * import endpoint, which already authorized the user. Anything wrong (wrong type, infected, quota)
     * throws, and the caller logs it; it never affects the import itself.
     */
    @Transactional
    public void archiveImport(MultipartFile file, String label, UUID requestedBranchId) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        // The import endpoint already authorised the user; subscription is a
        // separate layer and must still allow the upload itself.
        planEntitlementService.assertFeatureAllowed(
                user.organizationId(), PlanEntitlementService.ASSET_UPLOAD, "file uploads");
        if (file == null || file.isEmpty() || file.getSize() > maxFileBytes) {
            return;
        }

        byte[] data = readBytes(file);
        AssetValidator.Detected detected;
        try {
            detected = validator.validate(file.getOriginalFilename(), data, AssetCategory.IMPORT_FILE, maxFileBytes);
        } catch (IllegalArgumentException notASpreadsheet) {
            log.info("Import sheet not archived: {}", notASpreadsheet.getMessage());
            return;
        }

        UUID branchId = requestedBranchId != null
                && branchRepository.findByIdAndOrganizationId(requestedBranchId, user.organizationId()).isPresent()
                ? requestedBranchId
                : null;

        virusScanner.assertClean(data);
        persist(user, data, detected, AssetCategory.IMPORT_FILE,
                (label == null || label.isBlank() ? "Import" : label) + " - " + detected.safeFileName(), branchId);
    }

    /** Quota check, private storage, database row. The file is removed again if the transaction fails. */
    private Asset persist(AuthenticatedUser user, byte[] data, AssetValidator.Detected detected,
                          AssetCategory category, String name, UUID branchId) {
        UUID organizationId = user.organizationId();

        long effectiveLimit = maxTotalBytes;
        java.util.Optional<Long> planLimitMb =
                planEntitlementService.limit(organizationId, PlanEntitlementService.STORAGE_LIMIT_MB);
        if (planLimitMb.isPresent()) {
            effectiveLimit = Math.min(effectiveLimit, planLimitMb.get() * 1024L * 1024L);
        }
        if (assetRepository.totalBytesForOrganization(organizationId)
                + restrictedAttachmentRepository.totalActiveBytesForOrganization(organizationId)
                + data.length > effectiveLimit) {
            throw new ConflictException("Your school's storage limit has been reached. Delete unused files first.");
        }

        String key = organizationId + "/" + UUID.randomUUID();      // server-generated, school-prefixed
        storage.store(key, data);
        deleteBlobUnlessCommitted(key);

        try {
            Asset asset = new Asset();
            asset.setOrganizationId(organizationId);
            asset.setBranchId(branchId);
            asset.setCategory(category);
            asset.setDisplayName(cleanName(name, detected.safeFileName()));
            asset.setOriginalFilename(detected.safeFileName());
            asset.setStorageKey(key);
            asset.setContentType(detected.contentType());
            asset.setSizeBytes(data.length);
            asset.setSha256(sha256(data));
            asset.setUploadedBy(user.userId());
            return assetRepository.saveAndFlush(asset);
        } catch (RuntimeException e) {
            storage.delete(key);
            throw e;
        }
    }

    private static byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("The uploaded file could not be read");
        }
    }

    @Transactional(readOnly = true)
    public Page<AssetResponse> list(AssetQueryRepository.Filters filters, Pageable pageable) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        Visibility v = visibility(user);

        Page<Asset> page = assetQueryRepository.search(
                new AssetQueryRepository.Scope(user.organizationId(), v.orgWide, v.branchId), filters, pageable);

        UUID logoId = currentLogoId(user.organizationId());
        Map<UUID, UploaderResponse> uploaders = uploaders(page.getContent());
        return page.map(a -> map(a, logoId, uploaders));
    }

    @Transactional(readOnly = true)
    public AssetResponse get(UUID assetId) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        return toResponse(loadVisible(assetId, user), user.organizationId());
    }

    @Transactional(readOnly = true)
    public AssetContent content(UUID assetId) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        return read(loadVisible(assetId, user));
    }

    @Transactional(readOnly = true)
    public AssetContent studentPhotoContent(UUID assetId, UUID organizationId, UUID branchId) {
        Asset asset = assetRepository.findByIdAndOrganizationId(assetId, organizationId)
                .filter(candidate -> candidate.getCategory() == AssetCategory.IMAGE)
                .filter(candidate -> candidate.getBranchId() == null || candidate.getBranchId().equals(branchId))
                .orElseThrow(() -> new ResourceNotFoundException("Student photo not found"));
        return read(asset);
    }

    /**
     * Reads a file whose access has already been decided by the calling feature (for example an
     * assignment attachment checked against its roster or parent relationship). The caller is
     * responsible for that authorization; this method only handles private storage and headers.
     */
    @Transactional(readOnly = true)
    public AssetContent contentOf(Asset asset) {
        return read(asset);
    }

    @Transactional
    public void delete(UUID assetId) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        Asset asset = loadVisible(assetId, user);

        if (assetRepository.isReferencedByReportCard(assetId)) {
            throw new ConflictException("This image is used by report-card signatures. Replace the signature first; issued report cards retain their original image.");
        }
        if (assetRepository.isReferencedByQuestionBank(assetId)) {
            throw new ConflictException("This file is used by a question version. Remove the reference from every question version before deleting it.");
        }
        if (brandingRepository.findById(user.organizationId())
                .map(OrganizationBranding::getStampAssetId)
                .filter(assetId::equals).isPresent()) {
            throw new ConflictException("Remove or replace the school report-card stamp in Organization Settings before deleting this image.");
        }

        brandingRepository.findById(user.organizationId())
                .filter(b -> assetId.equals(b.getLogoAssetId()))
                .ifPresent(b -> {                       // the logo goes with its file
                    b.setLogoAssetId(null);
                    b.setUpdatedBy(user.userId());
                    brandingRepository.saveAndFlush(b);
                });

        assetRepository.delete(asset);
        assetRepository.flush();
        deleteBlobAfterCommit(asset.getStorageKey());
    }

    @Transactional(readOnly = true)
    public StorageUsageResponse usage() {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        Visibility visibility = visibility(user);
        long usedBytes = visibility.orgWide
                ? assetRepository.totalBytesForOrganization(user.organizationId())
                : assetRepository.totalBytesForOrganizationAndVisibleBranch(
                        user.organizationId(), visibility.branchId);
        return new StorageUsageResponse(usedBytes, maxTotalBytes);
    }

    // ------------------------------------------------------------------
    // Branding (school logo)
    // ------------------------------------------------------------------

    /** Any signed-in member of the school may read its logo. */
    @Transactional(readOnly = true)
    public BrandingResponse branding() {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        UUID logoId = currentLogoId(user.organizationId());
        if (logoId == null) {
            return new BrandingResponse(null);
        }
        return assetRepository.findByIdAndOrganizationId(logoId, user.organizationId())
                .map(a -> new BrandingResponse(toResponse(a, user.organizationId())))
                .orElse(new BrandingResponse(null));
    }

    @Transactional(readOnly = true)
    public AssetContent logoContent() {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        UUID logoId = currentLogoId(user.organizationId());
        if (logoId == null) {
            throw new ResourceNotFoundException("This school has no logo yet");
        }
        Asset asset = assetRepository.findByIdAndOrganizationId(logoId, user.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("This school has no logo yet"));
        return read(asset);
    }

    @Transactional
    public BrandingResponse setLogo(UUID assetId) {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        Asset asset = loadVisible(assetId, user);

        if (asset.getBranchId() != null) {
            throw new IllegalArgumentException("The school logo must be a school-wide asset, not a branch asset");
        }
        if (!(asset.getContentType().equals("image/png") || asset.getContentType().equals("image/jpeg")
                || asset.getContentType().equals("image/webp"))) {
            throw new IllegalArgumentException("The logo must be a png, jpg or webp image");
        }
        if (asset.getSizeBytes() > maxLogoBytes) {
            throw new IllegalArgumentException("The logo is larger than " + (maxLogoBytes / 1024) + " KB");
        }

        OrganizationBranding branding = brandingRepository.findById(user.organizationId())
                .orElseGet(() -> {
                    OrganizationBranding b = new OrganizationBranding();
                    b.setOrganizationId(user.organizationId());
                    return b;
                });
        branding.setLogoAssetId(asset.getId());
        branding.setUpdatedBy(user.userId());
        brandingRepository.saveAndFlush(branding);      // the database also checks asset.organization = this school
        return new BrandingResponse(toResponse(asset, user.organizationId()));
    }

    @Transactional
    public void clearLogo() {
        AuthenticatedUser user = securityHelper.getAuthenticatedUser();
        brandingRepository.findById(user.organizationId()).ifPresent(b -> {
            b.setLogoAssetId(null);
            b.setUpdatedBy(user.userId());
            brandingRepository.save(b);
        });
    }

    // ------------------------------------------------------------------
    // Internals
    // ------------------------------------------------------------------

    private record Visibility(boolean orgWide, UUID branchId) {}

    private Visibility visibility(AuthenticatedUser user) {
        UUID branchId = BranchContext.getBranchId();
        boolean orgWide = authorizationService.hasOrganizationPermission(
                user.userId(), user.organizationId(), branchId, PERM_VIEW);
        return new Visibility(orgWide, branchId);
    }

    /** Asset of THIS school that THIS user may see; anything else is "not found". */
    private Asset loadVisible(UUID assetId, AuthenticatedUser user) {
        Asset asset = assetRepository.findByIdAndOrganizationId(assetId, user.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Asset not found"));
        Visibility v = visibility(user);
        boolean visible = v.orgWide
                || asset.getBranchId() == null
                || asset.getBranchId().equals(v.branchId);
        if (!visible) {
            throw new ResourceNotFoundException("Asset not found");
        }
        return asset;
    }

    private UUID resolveUploadBranch(AuthenticatedUser user, UUID requested) {
        UUID active = BranchContext.getBranchId();
        boolean organizationWideUpload = authorizationService.hasUnrestrictedOrganizationPermission(
                user.userId(), user.organizationId(), PERM_UPLOAD);

        if (requested != null) {
            branchRepository.findByIdAndOrganizationId(requested, user.organizationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Branch not found"));
            if (!organizationWideUpload && !authorizationService.hasPermission(
                    user.userId(), user.organizationId(), requested, PERM_UPLOAD)) {
                throw new AccessDeniedException("You do not have access to that branch");
            }
            return requested;
        }
        if (organizationWideUpload) {
            return null;                                  // school-wide
        }
        if (active == null) {
            throw new AccessDeniedException("Select a branch to upload to");
        }
        if (!authorizationService.hasPermission(
                user.userId(), user.organizationId(), active, PERM_UPLOAD)) {
            throw new AccessDeniedException("You do not have access to the active branch");
        }
        return active;                                    // branch staff upload to their own branch
    }

    private AssetContent read(Asset asset) {
        return new AssetContent(
                asset.getOriginalFilename(),
                asset.getContentType(),
                storage.read(asset.getStorageKey()),
                asset.getSha256(),
                asset.getContentType().startsWith("image/"));
    }

    private UUID currentLogoId(UUID organizationId) {
        return brandingRepository.findById(organizationId)
                .map(OrganizationBranding::getLogoAssetId)
                .orElse(null);
    }

    private AssetResponse toResponse(Asset asset, UUID organizationId) {
        return map(asset, currentLogoId(organizationId), uploaders(List.of(asset)));
    }

    private AssetResponse map(Asset a, UUID logoId, Map<UUID, UploaderResponse> uploaders) {
        return new AssetResponse(
                a.getId(), a.getDisplayName(), a.getOriginalFilename(), a.getCategory(),
                a.getContentType(), a.getSizeBytes(), a.getSha256(), a.getBranchId(),
                uploaders.get(a.getUploadedBy()), a.getId().equals(logoId), a.getCreatedAt());
    }

    private Map<UUID, UploaderResponse> uploaders(Collection<Asset> assets) {
        Set<UUID> ids = assets.stream().map(Asset::getUploadedBy).collect(Collectors.toSet());
        Map<UUID, UploaderResponse> result = new HashMap<>();
        if (ids.isEmpty()) return result;
        for (User u : userRepository.findAllById(ids)) {
            String name = ((u.getFirstName() == null ? "" : u.getFirstName()) + " "
                    + (u.getLastName() == null ? "" : u.getLastName())).trim();
            result.put(u.getId(), new UploaderResponse(u.getId(), name.isBlank() ? u.getEmail() : name));
        }
        return result;
    }

    private static String cleanName(String requested, String fallback) {
        String n = requested == null ? "" : requested.replaceAll("\\p{Cntrl}", "").trim();
        if (n.isEmpty()) n = fallback;
        return n.length() > 200 ? n.substring(0, 200) : n;
    }

    private static String sha256(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder(64);
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** If the surrounding transaction does not commit, the just-written file must not stay behind. */
    private void deleteBlobUnlessCommitted(String key) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) storage.delete(key);
                }
            });
        }
    }

    /** Deleting the file only after the row deletion is safely committed. */
    private void deleteBlobAfterCommit(String key) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    storage.delete(key);
                }
            });
        } else {
            storage.delete(key);
        }
    }
}
