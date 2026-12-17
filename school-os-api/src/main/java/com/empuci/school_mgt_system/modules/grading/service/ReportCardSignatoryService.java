package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.grading.dto.request.BranchReportCardSignatoryRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.ReportCardSignatureUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardSignatorySettingsResponse;
import com.empuci.school_mgt_system.modules.grading.entity.ReportCardBranchSignatory;
import com.empuci.school_mgt_system.modules.grading.entity.ReportCardUserSignature;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.repository.ReportCardBranchSignatoryRepository;
import com.empuci.school_mgt_system.modules.grading.repository.ReportCardUserSignatureRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.dto.response.AssetResponse;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.entity.OrganizationBranding;
import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.repository.OrganizationBrandingRepository;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReportCardSignatoryService {
    private final ReportCardBranchSignatoryRepository branchSignatories;
    private final ReportCardUserSignatureRepository userSignatures;
    private final BranchRepository branches;
    private final UserRepository users;
    private final ClassSectionRepository sections;
    private final AssetRepository assets;
    private final OrganizationBrandingRepository branding;
    private final TermResultRepository termResults;
    private final AssetService assetService;
    private final AuthorizationService authorization;
    private final SecurityContextHelper security;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public ReportCardSignatorySettingsResponse getBranchSettings(UUID branchId) {
        AuthenticatedUser actor = authenticated();
        branches.findByIdAndOrganizationId(branchId, actor.organizationId())
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Branch not found"));
        ReportCardBranchSignatory branch = branchSignatories
                .findByBranchIdAndOrganizationId(branchId, actor.organizationId()).orElse(null);
        if (!canViewBranch(actor, branchId, branch)) {
            throw new AccessDeniedException("You do not have access to this branch's report-card signatory settings.");
        }
        return mapSettings(actor, branchId, branch);
    }

    private ReportCardSignatorySettingsResponse mapSettings(
            AuthenticatedUser actor, UUID branchId, ReportCardBranchSignatory branch) {
        ReportCardUserSignature teacher = userSignatures
                .findByUserIdAndOrganizationId(actor.userId(), actor.organizationId()).orElse(null);
        OrganizationBranding orgBranding = branding.findById(actor.organizationId()).orElse(null);
        UUID headId = branch == null ? null : branch.getHeadTeacherUserId();
        User head = headId == null ? null : users.findByOrganizationIdAndId(actor.organizationId(), headId).orElse(null);
        return new ReportCardSignatorySettingsResponse(
                branchId, headId, fullName(head), branch == null ? "Principal" : branch.getTitle(),
                branch == null ? "DEFAULT" : branch.getSignatureMode(), branch == null ? null : branch.getSignatureAssetId(),
                branch == null ? 1 : branch.getConfigurationVersion(), branch != null && branch.isLocked(),
                teacher == null ? "DEFAULT" : teacher.getSignatureMode(), teacher == null ? null : teacher.getSignatureAssetId(),
                teacher == null ? 1 : teacher.getConfigurationVersion(), orgBranding == null ? null : orgBranding.getStampAssetId(),
                isAssignedTeacher(actor) || isSchoolOwner(actor),
                branchId != null && (isSchoolOwner(actor) || (branch != null && actor.userId().equals(branch.getHeadTeacherUserId()))));
    }

    @Transactional
    public ReportCardSignatorySettingsResponse assignHeadTeacher(UUID branchId, BranchReportCardSignatoryRequest request) {
        AuthenticatedUser actor = authenticated();
        assertBranchAccess(actor, branchId);
        branches.findByIdAndOrganizationId(branchId, actor.organizationId())
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Branch not found"));
        ReportCardBranchSignatory config = getOrCreateBranch(actor.organizationId(), branchId);
        if (config.isLocked()) throw new ConflictException("Unlock this branch's signatory settings before changing its head-teacher assignment.");
        UUID previous = config.getHeadTeacherUserId();
        if (request.headTeacherUserId() != null) {
            users.findByOrganizationIdAndId(actor.organizationId(), request.headTeacherUserId())
                    .filter(user -> Boolean.TRUE.equals(user.getIsActive()))
                    .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Staff member not found"));
        }
        config.setHeadTeacherUserId(request.headTeacherUserId());
        config.setTitle(request.title() == null || request.title().isBlank() ? "Principal" : request.title().trim());
        if (!java.util.Objects.equals(previous, request.headTeacherUserId())) {
            config.setSignatureMode("DEFAULT");
            config.setSignatureAssetId(null);
        }
        touch(config, actor.userId());
        branchSignatories.save(config);
        audit.record(user(actor), branchId, "REPORT_CARD_HEAD_TEACHER_ASSIGNED", "BRANCH_REPORT_CARD_SIGNATORY", branchId,
                "Head-teacher assignment changed from " + previous + " to " + request.headTeacherUserId());
        return getBranchSettings(branchId);
    }

    @Transactional
    public ReportCardSignatorySettingsResponse updateTeacherSignature(ReportCardSignatureUpdateRequest request) {
        AuthenticatedUser actor = authenticated();
        requireAssignedTeacher(actor);
        String mode = normalizeMode(request.signatureMode());
        Asset asset = requireImage(request.signatureAssetId(), actor.organizationId(), mode);
        ReportCardUserSignature signature = userSignatures
                .findByUserIdAndOrganizationId(actor.userId(), actor.organizationId())
                .orElseGet(() -> newUserSignature(actor));
        signature.setSignatureMode(mode);
        signature.setSignatureAssetId(asset == null ? null : asset.getId());
        signature.setConfigurationVersion(signature.getConfigurationVersion() + 1);
        signature.setUpdatedAt(Instant.now());
        userSignatures.save(signature);
        audit.record(user(actor), null, "REPORT_CARD_TEACHER_SIGNATURE_UPDATED", "USER_REPORT_CARD_SIGNATURE", actor.userId(),
                "Teacher signature mode changed to " + mode);
        return getMySettings();
    }

    @Transactional(readOnly = true)
    public ReportCardSignatorySettingsResponse getMySettings() {
        AuthenticatedUser actor = authenticated();
        UUID branchId = com.empuci.school_mgt_system.security.BranchContext.getBranchId();
        if (branchId == null) {
            branchId = branches.findFirstByOrganizationIdAndIsDefaultTrue(actor.organizationId())
                    .or(() -> branches.findByOrganizationId(actor.organizationId()).stream().findFirst())
                    .map(com.empuci.school_mgt_system.modules.organization.entity.Branch::getId)
                    .orElse(null);
        }
        if (branchId == null) {
            ReportCardUserSignature teacher = userSignatures.findByUserIdAndOrganizationId(actor.userId(), actor.organizationId()).orElse(null);
            OrganizationBranding orgBranding = branding.findById(actor.organizationId()).orElse(null);
            return new ReportCardSignatorySettingsResponse(null, null, null, null, null, null, 1, false,
                    teacher == null ? "DEFAULT" : teacher.getSignatureMode(), teacher == null ? null : teacher.getSignatureAssetId(),
                    teacher == null ? 1 : teacher.getConfigurationVersion(), orgBranding == null ? null : orgBranding.getStampAssetId(),
                    isAssignedTeacher(actor) || isSchoolOwner(actor), false);
        }
        ReportCardBranchSignatory branch = branchSignatories
                .findByBranchIdAndOrganizationId(branchId, actor.organizationId()).orElse(null);
        return mapSettings(actor, branchId, branch);
    }

    @Transactional
    public ReportCardSignatorySettingsResponse updateHeadTeacherSignature(UUID branchId, ReportCardSignatureUpdateRequest request) {
        AuthenticatedUser actor = authenticated();
        ReportCardBranchSignatory config = requireEditableHeadTeacherConfig(actor, branchId);
        if (config.isLocked()) throw new ConflictException("This branch's signatory settings are locked. Ask the school owner to unlock them.");
        String mode = normalizeMode(request.signatureMode());
        Asset asset = requireImage(request.signatureAssetId(), actor.organizationId(), mode);
        config.setSignatureMode(mode);
        config.setSignatureAssetId(asset == null ? null : asset.getId());
        touch(config, actor.userId());
        branchSignatories.save(config);
        audit.record(user(actor), branchId, "REPORT_CARD_HEAD_TEACHER_SIGNATURE_UPDATED", "BRANCH_REPORT_CARD_SIGNATORY", branchId,
                "Head-teacher signature mode changed to " + mode);
        return getBranchSettings(branchId);
    }

    @Transactional
    public ReportCardSignatorySettingsResponse setLocked(UUID branchId, boolean locked) {
        AuthenticatedUser actor = authenticated();
        assertBranchAccess(actor, branchId);
        ReportCardBranchSignatory config = getOrCreateBranch(actor.organizationId(), branchId);
        config.setLocked(locked);
        touch(config, actor.userId());
        branchSignatories.save(config);
        audit.record(user(actor), branchId, locked ? "REPORT_CARD_SIGNATORY_LOCKED" : "REPORT_CARD_SIGNATORY_UNLOCKED",
                "BRANCH_REPORT_CARD_SIGNATORY", branchId, locked ? "Branch signatory configuration locked" : "Branch signatory configuration unlocked");
        return getBranchSettings(branchId);
    }

    @Transactional
    public UUID updateSchoolStamp(UUID assetId) {
        AuthenticatedUser actor = authenticated();
        requireOrganizationSettingsUpdate(actor);
        Asset asset = assetId == null ? null : requireImage(assetId, actor.organizationId(), "CUSTOM");
        OrganizationBranding row = branding.findById(actor.organizationId()).orElseGet(() -> {
            OrganizationBranding created = new OrganizationBranding();
            created.setOrganizationId(actor.organizationId());
            return created;
        });
        row.setStampAssetId(asset == null ? null : asset.getId());
        row.setUpdatedBy(actor.userId());
        row.setUpdatedAt(Instant.now());
        branding.save(row);
        audit.record(user(actor), null, "REPORT_CARD_SCHOOL_STAMP_UPDATED", "ORGANIZATION_BRANDING", actor.organizationId(),
                asset == null ? "School report-card stamp removed" : "School report-card stamp changed to asset " + asset.getId());
        return row.getStampAssetId();
    }

    @Transactional
    public AssetResponse uploadTeacherSignature(MultipartFile file) {
        AuthenticatedUser actor = authenticated();
        requireAssignedTeacher(actor);
        return assetService.uploadReportCardImage(file, "Class teacher signature");
    }

    @Transactional
    public AssetResponse uploadHeadTeacherSignature(UUID branchId, MultipartFile file) {
        AuthenticatedUser actor = authenticated();
        ReportCardBranchSignatory config = requireEditableHeadTeacherConfig(actor, branchId);
        if (config.isLocked()) throw new ConflictException("This branch's signatory settings are locked. Ask the school owner to unlock them.");
        return assetService.uploadReportCardImage(file, "Head teacher signature");
    }

    private ReportCardBranchSignatory requireEditableHeadTeacherConfig(AuthenticatedUser actor, UUID branchId) {
        branches.findByIdAndOrganizationId(branchId, actor.organizationId())
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Branch not found"));
        if (isSchoolOwner(actor)) {
            return getOrCreateBranch(actor.organizationId(), branchId);
        }
        ReportCardBranchSignatory config = branchSignatories
                .findByBranchIdAndOrganizationId(branchId, actor.organizationId())
                .orElseThrow(() -> new AccessDeniedException("You have not been delegated as this branch's head teacher."));
        if (!actor.userId().equals(config.getHeadTeacherUserId())) {
            throw new AccessDeniedException("You have not been delegated as this branch's head teacher.");
        }
        return config;
    }

    @Transactional
    public AssetResponse uploadSchoolStamp(MultipartFile file) {
        requireOrganizationSettingsUpdate(authenticated());
        return assetService.uploadReportCardImage(file, "School report-card stamp");
    }

    private void requireOrganizationSettingsUpdate(AuthenticatedUser actor) {
        if (!authorization.hasOrganizationPermission(
                actor.userId(), actor.organizationId(), null, "SCHOOL_SETTINGS_UPDATE")) {
            throw new AccessDeniedException("Organization-scoped school settings permission is required.");
        }
    }

    public Map<String, Object> snapshotFor(TermResult result) {
        if (result.getStatus() == null || !result.getStatus().name().equals("FINALIZED")) {
            return buildSnapshot(result);
        }
        Map<String, Object> stored = result.getSignatorySnapshot();
        Map<String, Object> resolved = stored == null ? new LinkedHashMap<>() : new LinkedHashMap<>(stored);
        boolean missingTeacher = isBlankText(resolved.get("teacherName"));
        boolean missingHead = isBlankText(resolved.get("headTeacherName"));
        if (!missingTeacher && !missingHead) {
            return resolved;
        }
        // Snapshot values always take precedence; only fill uncaptured teacher/head-teacher entries from live settings.
        Map<String, Object> live = buildSnapshot(result);
        if (missingTeacher && !isBlankText(live.get("teacherName"))) {
            resolved.put("teacherName", live.get("teacherName"));
            if (isBlankText(resolved.get("teacherTitle")) && !isBlankText(live.get("teacherTitle"))) {
                resolved.put("teacherTitle", live.get("teacherTitle"));
            }
            if (resolved.get("teacherSignatureAssetId") == null && live.get("teacherSignatureAssetId") != null) {
                resolved.put("teacherSignatureAssetId", live.get("teacherSignatureAssetId"));
                resolved.put("teacherSignatureMode", live.get("teacherSignatureMode"));
            }
        }
        if (missingHead && !isBlankText(live.get("headTeacherName"))) {
            resolved.put("headTeacherName", live.get("headTeacherName"));
            if (isBlankText(resolved.get("headTeacherTitle")) && !isBlankText(live.get("headTeacherTitle"))) {
                resolved.put("headTeacherTitle", live.get("headTeacherTitle"));
            }
            if (resolved.get("headTeacherSignatureAssetId") == null && live.get("headTeacherSignatureAssetId") != null) {
                resolved.put("headTeacherSignatureAssetId", live.get("headTeacherSignatureAssetId"));
                resolved.put("headTeacherSignatureMode", live.get("headTeacherSignatureMode"));
            }
        }
        return resolved;
    }

    private static boolean isBlankText(Object value) {
        return !(value instanceof String text) || text.isBlank();
    }

    public void captureSnapshot(TermResult result) {
        if (result.getSignatorySnapshot() != null) return;
        Map<String, Object> snapshot = buildSnapshot(result);
        result.setSignatorySnapshot(snapshot);
        result.setTeacherSignatureAssetId(uuid(snapshot, "teacherSignatureAssetId"));
        result.setHeadTeacherSignatureAssetId(uuid(snapshot, "headTeacherSignatureAssetId"));
        result.setSchoolStampAssetId(uuid(snapshot, "schoolStampAssetId"));
    }

    public Asset requireSnapshotAsset(UUID assetId, UUID organizationId) {
        return assets.findByIdAndOrganizationId(assetId, organizationId)
                .filter(asset -> asset.getCategory() == AssetCategory.IMAGE || asset.getCategory() == AssetCategory.LOGO)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Report-card image not found"));
    }

    @Transactional(readOnly = true)
    public boolean isReportCardAssetAvailable(UUID studentId, UUID termId, UUID assetId, UUID organizationId) {
        TermResult result = termResults.findByStudentProfileIdAndTermId(studentId, termId).orElse(null);
        if (result != null) {
            if (references(result.getSignatorySnapshot(), assetId, "teacherSignatureAssetId",
                    "headTeacherSignatureAssetId", "schoolStampAssetId")) return true;
            if (references(snapshotFor(result), assetId, "teacherSignatureAssetId",
                    "headTeacherSignatureAssetId", "schoolStampAssetId")) return true;
            if (references(result.getTemplateSnapshot(), assetId, "schoolLogoAssetId", "schoolStampAssetId")) return true;
        }
        OrganizationBranding current = branding.findById(organizationId).orElse(null);
        return current != null && (assetId.equals(current.getLogoAssetId()) || assetId.equals(current.getStampAssetId()));
    }

    private boolean references(Map<String, Object> snapshot, UUID assetId, String... keys) {
        if (snapshot == null || assetId == null) return false;
        for (String key : keys) {
            if (assetId.toString().equals(String.valueOf(snapshot.get(key)))) return true;
        }
        return false;
    }

    private Map<String, Object> buildSnapshot(TermResult result) {
        if (result == null) return Map.of();
        com.empuci.school_mgt_system.modules.organization.entity.Organization organization =
                result.getStudentProfile() != null && result.getStudentProfile().getOrganization() != null
                        ? result.getStudentProfile().getOrganization()
                        : result.getClassSection() != null ? result.getClassSection().getOrganization() : null;
        if (organization == null || organization.getId() == null) return Map.of();
        UUID organizationId = organization.getId();
        ClassSection section = result.getClassSection();
        UUID branchId = section == null || section.getBranch() == null ? null : section.getBranch().getId();
        UUID teacherId = section == null || section.getClassTeacher() == null ? null : section.getClassTeacher().getId();
        User teacher = teacherId == null ? null : users.findByOrganizationIdAndId(organizationId, teacherId).orElse(null);
        ReportCardUserSignature teacherConfig = teacherId == null ? null
                : userSignatures.findByUserIdAndOrganizationId(teacherId, organizationId).orElse(null);
        ReportCardBranchSignatory headConfig = branchId == null ? null
                : branchSignatories.findByBranchIdAndOrganizationId(branchId, organizationId).orElse(null);
        User head = headConfig == null || headConfig.getHeadTeacherUserId() == null ? null
                : users.findByOrganizationIdAndId(organizationId, headConfig.getHeadTeacherUserId()).orElse(null);
        String resolvedHeadName = fullName(head);
        if (resolvedHeadName == null || resolvedHeadName.isBlank()) {
            resolvedHeadName = configuredPrincipalName(organization);
        }
        String resolvedHeadTitle = headConfig == null || headConfig.getTitle() == null || headConfig.getTitle().isBlank()
                ? "Principal" : headConfig.getTitle();
        OrganizationBranding orgBranding = branding.findById(organizationId).orElse(null);
        UUID teacherAsset = teacherConfig == null || !"CUSTOM".equals(teacherConfig.getSignatureMode()) ? null : teacherConfig.getSignatureAssetId();
        UUID headAsset = headConfig == null || !"CUSTOM".equals(headConfig.getSignatureMode()) ? null : headConfig.getSignatureAssetId();
        UUID stampAsset = orgBranding == null ? null : orgBranding.getStampAssetId();
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("branchId", branchId);
        snapshot.put("branchConfigurationVersion", headConfig == null ? 1 : headConfig.getConfigurationVersion());
        snapshot.put("teacherUserId", teacherId);
        snapshot.put("teacherName", fullName(teacher));
        snapshot.put("teacherTitle", "Class teacher");
        snapshot.put("teacherSignatureMode", teacherConfig == null ? "DEFAULT" : teacherConfig.getSignatureMode());
        snapshot.put("teacherSignatureAssetId", teacherAsset);
        snapshot.put("teacherSignatureSha256", checksum(teacherAsset, organizationId));
        snapshot.put("teacherConfigurationVersion", teacherConfig == null ? 1 : teacherConfig.getConfigurationVersion());
        snapshot.put("headTeacherUserId", head == null ? null : head.getId());
        snapshot.put("headTeacherName", resolvedHeadName);
        snapshot.put("headTeacherTitle", resolvedHeadTitle);
        snapshot.put("headTeacherSignatureMode", headConfig == null ? "DEFAULT" : headConfig.getSignatureMode());
        snapshot.put("headTeacherSignatureAssetId", headAsset);
        snapshot.put("headTeacherSignatureSha256", checksum(headAsset, organizationId));
        snapshot.put("schoolStampAssetId", stampAsset);
        snapshot.put("schoolStampSha256", checksum(stampAsset, organizationId));
        snapshot.put("finalizedAt", Instant.now().toString());
        return snapshot;
    }

    private String checksum(UUID assetId, UUID organizationId) {
        return assetId == null ? null : assets.findByIdAndOrganizationId(assetId, organizationId).map(Asset::getSha256).orElse(null);
    }

    private Asset requireImage(UUID assetId, UUID organizationId, String mode) {
        if (!"CUSTOM".equals(mode)) return null;
        if (assetId == null) throw new IllegalArgumentException("Choose a signature image or use the generated default");
        return assets.findByIdAndOrganizationId(assetId, organizationId)
                .filter(asset -> asset.getCategory() == AssetCategory.IMAGE && asset.getBranchId() == null)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Organization-wide signature image not found"));
    }

    private void requireAssignedTeacher(AuthenticatedUser actor) {
        if (!isAssignedTeacher(actor) && !isSchoolOwner(actor)) {
            throw new AccessDeniedException("A class teacher assignment is required to manage a teacher signature.");
        }
    }

    private boolean isSchoolOwner(AuthenticatedUser actor) {
        return actor != null && authorization.getUserRoles(actor.userId(), actor.organizationId())
                .stream()
                .anyMatch(role -> "SCHOOL_OWNER".equalsIgnoreCase(role));
    }

    private boolean canViewBranch(AuthenticatedUser actor, UUID branchId, ReportCardBranchSignatory branch) {
        return isSchoolOwner(actor)
                || authorization.hasPermission(actor.userId(), actor.organizationId(), branchId, "SCHOOL_SETTINGS_VIEW")
                || (branch != null && actor.userId().equals(branch.getHeadTeacherUserId()));
    }

    private boolean isAssignedTeacher(AuthenticatedUser actor) {
        return sections.findActiveByClassTeacherIdAndOrganizationId(actor.userId(), actor.organizationId())
                .stream().anyMatch(section -> section.getOrganization() != null
                        && actor.organizationId().equals(section.getOrganization().getId())
                        && section.getClassTeacher() != null
                        && actor.userId().equals(section.getClassTeacher().getId())
                        && Boolean.TRUE.equals(section.getIsActive()));
    }

    private void assertBranchAccess(AuthenticatedUser actor, UUID branchId) {
        branches.findByIdAndOrganizationId(branchId, actor.organizationId())
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Branch not found"));
        if (!canManageBranch(actor, branchId)) throw new AccessDeniedException("You do not have access to this branch.");
    }

    private boolean canManageBranch(AuthenticatedUser actor, UUID branchId) {
        return authorization.hasOrganizationScope(actor.userId(), actor.organizationId())
                || authorization.hasBranchAccess(actor.userId(), actor.organizationId(), branchId);
    }

    private ReportCardBranchSignatory getOrCreateBranch(UUID organizationId, UUID branchId) {
        return branchSignatories.findByBranchIdAndOrganizationId(branchId, organizationId).orElseGet(() -> {
            ReportCardBranchSignatory created = new ReportCardBranchSignatory();
            created.setBranchId(branchId);
            created.setOrganizationId(organizationId);
            return branchSignatories.save(created);
        });
    }

    private ReportCardUserSignature newUserSignature(AuthenticatedUser actor) {
        ReportCardUserSignature signature = new ReportCardUserSignature();
        signature.setUserId(actor.userId());
        signature.setOrganizationId(actor.organizationId());
        return signature;
    }

    private void touch(ReportCardBranchSignatory config, UUID userId) {
        config.setConfigurationVersion(config.getConfigurationVersion() + 1);
        config.setUpdatedBy(userId);
        config.setUpdatedAt(Instant.now());
    }

    private AuthenticatedUser authenticated() {
        AuthenticatedUser user = security.getAuthenticatedUser();
        if (user == null) throw new AccessDeniedException("Authentication is required");
        return user;
    }

    private User user(AuthenticatedUser actor) {
        return users.findByOrganizationIdAndId(actor.organizationId(), actor.userId())
                .orElseThrow(() -> new AccessDeniedException("Authenticated user not found"));
    }

    private static String normalizeMode(String mode) {
        String normalized = mode == null ? "" : mode.trim().toUpperCase(java.util.Locale.ROOT);
        if (!normalized.equals("DEFAULT") && !normalized.equals("CUSTOM")) throw new IllegalArgumentException("Signature mode must be DEFAULT or CUSTOM");
        return normalized;
    }

    private static UUID uuid(Map<String, Object> source, String key) {
        Object value = source.get(key);
        return value instanceof UUID uuid ? uuid : value instanceof String text ? UUID.fromString(text) : null;
    }

    private static String fullName(User user) {
        if (user == null) return null;
        String name = ((user.getFirstName() == null ? "" : user.getFirstName()) + " "
                + (user.getLastName() == null ? "" : user.getLastName())).trim();
        return name.isBlank() ? user.getEmail() : name;
    }

    private static String configuredPrincipalName(
            com.empuci.school_mgt_system.modules.organization.entity.Organization organization) {
        if (organization == null || organization.getBrandingConfig() == null) return null;
        Object raw = organization.getBrandingConfig().get("principalName");
        if (raw instanceof String name) {
            String trimmed = name.trim();
            return trimmed.isEmpty() ? null : trimmed;
        }
        return null;
    }
}
