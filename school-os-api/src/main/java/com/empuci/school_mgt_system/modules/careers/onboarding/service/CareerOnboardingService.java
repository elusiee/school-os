package com.empuci.school_mgt_system.modules.careers.onboarding.service;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.modules.audit.repository.AuditLogRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.careers.application.service.CareerApplicationService;
import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOffer;
import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOfferStatus;
import com.empuci.school_mgt_system.modules.careers.onboarding.dto.TemplateCategoryResponse;
import com.empuci.school_mgt_system.modules.careers.onboarding.dto.TemplateCategoryWithItemsResponse;
import com.empuci.school_mgt_system.modules.careers.onboarding.dto.TemplateItemResponse;
import com.empuci.school_mgt_system.modules.careers.onboarding.dto.TemplateResponse;
import com.empuci.school_mgt_system.modules.careers.onboarding.dto.TemplateVersionDetailResponse;
import com.empuci.school_mgt_system.modules.careers.onboarding.dto.TemplateVersionSummaryResponse;
import com.empuci.school_mgt_system.modules.careers.onboarding.entity.*;
import com.empuci.school_mgt_system.modules.careers.onboarding.repository.*;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.RecruitmentScopeContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.Locale;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class CareerOnboardingService {

    public static final String PERM_VIEW = "CAREER_ONBOARDING_VIEW";
    public static final String PERM_MANAGE = "CAREER_ONBOARDING_MANAGE";
    public static final String PERM_TEMPLATE_MANAGE = "CAREER_ONBOARDING_TEMPLATE_MANAGE";
    public static final String PERM_APPROVE = "CAREER_ONBOARDING_APPROVE";
    public static final String SCHOOL_WIDE_RECRUITMENT_PERMISSION = "CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES";

    private final CareerOnboardingHandoffRepository handoffRepository;
    private final CareerOnboardingTemplateRepository templateRepository;
    private final CareerOnboardingTemplateVersionRepository templateVersionRepository;
    private final CareerOnboardingTemplateCategoryRepository templateCategoryRepository;
    private final CareerOnboardingTemplateItemRepository templateItemRepository;
    private final CareerOnboardingHandoffCategoryRepository handoffCategoryRepository;
    private final CareerOnboardingHandoffItemRepository handoffItemRepository;
    private final CareerOnboardingEvidenceRepository evidenceRepository;
    private final AuditLogRepository auditLogRepository;
    private final AuditService auditService;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityContextHelper;
    private final UserRepository userRepository;
    private final AssetStorage assetStorage;
    private final VirusScanner virusScanner;

    @Transactional
    public CareerOnboardingHandoff ensureHandoffForAcceptedOffer(CareerOffer offer) {
        if (offer == null || offer.getStatus() != CareerOfferStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Onboarding can only be created for accepted offers.");
        }
        UUID offerId = offer.getId();
        var existing = handoffRepository.findByOfferIdForUpdate(offerId);
        if (existing.isPresent()) {
            return existing.get();
        }
        UUID orgId = offer.getOrganization().getId();
        TenantContext.setOrganizationId(orgId);
        CareerOnboardingTemplate template = ensureDefaultTemplate(orgId);
        CareerOnboardingTemplateVersion version = latestPublishedVersion(template.getId());
        if (version == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No published onboarding template version available.");
        }
        CareerOnboardingHandoff handoff = CareerOnboardingHandoff.builder()
                .organization(offer.getOrganization())
                .branch(offer.getBranch())
                .offer(offer)
                .application(offer.getApplication())
                .candidate(offer.getApplication().getCandidate())
                .template(template)
                .templateVersion(version)
                .status(OnboardingHandoffStatus.PENDING)
                .snapshotRoleTitle(offer.getRoleTitleSnapshot())
                .snapshotEmploymentType(offer.getEmploymentType())
                .snapshotCompensationAmount(offer.getCompensationAmount())
                .snapshotCurrency(offer.getCurrency())
                .snapshotPaymentFrequency(offer.getPaymentFrequency())
                .snapshotProposedStartDate(offer.getProposedStartDate())
                .snapshotCandidateTerms(offer.getCandidateTerms())
                .build();
        handoff = handoffRepository.save(handoff);
        snapshotFromTemplate(handoff, version);
        try {
            auditService.recordSystemEvent(offer.getBranch() != null ? offer.getBranch().getId() : null,
                    "CAREER_ONBOARDING_HANDOFF_CREATED", "CAREER_ONBOARDING_HANDOFF", handoff.getId(),
                    "offer_id=" + offerId + "; application_id=" + offer.getApplication().getId() + "; actor_type=system");
        } catch (Exception e) {
            log.warn("Audit record failed for CAREER_ONBOARDING_HANDOFF_CREATED: {}", e.getMessage());
        }
        return handoff;
    }

    private CareerOnboardingTemplate ensureDefaultTemplate(UUID orgId) {
        List<CareerOnboardingTemplate> list = templateRepository.findByOrganizationIdOrderByNameAsc(orgId);
        for (CareerOnboardingTemplate t : list) {
            if (!Boolean.TRUE.equals(t.getArchived())) return t;
        }
        var org = new com.empuci.school_mgt_system.modules.organization.entity.Organization();
        org.setId(orgId);
        CareerOnboardingTemplate t = CareerOnboardingTemplate.builder().organization(org).name("Default Onboarding").archived(false).build();
        t = templateRepository.save(t);
        CareerOnboardingTemplateVersion v = CareerOnboardingTemplateVersion.builder()
                .template(t).organization(org).versionNumber(1).status("PUBLISHED").publishedAt(Instant.now()).build();
        v = templateVersionRepository.save(v);
        int order = 1;
        var cat1 = templateCategoryRepository.save(CareerOnboardingTemplateCategory.builder().templateVersion(v).organization(org).name("Personal information").sortOrder(order++).build());
        templateItemRepository.save(CareerOnboardingTemplateItem.builder().category(cat1).organization(org).title("Verify personal information").required(true).sortOrder(1).build());
        templateItemRepository.save(CareerOnboardingTemplateItem.builder().category(cat1).organization(org).title("Confirm contact information").required(true).sortOrder(2).build());
        var cat2 = templateCategoryRepository.save(CareerOnboardingTemplateCategory.builder().templateVersion(v).organization(org).name("Identity verification").sortOrder(order++).build());
        templateItemRepository.save(CareerOnboardingTemplateItem.builder().category(cat2).organization(org).title("Verify identity documentation (e.g. national ID/passport)").required(true).sortOrder(1).build());
        var cat3 = templateCategoryRepository.save(CareerOnboardingTemplateCategory.builder().templateVersion(v).organization(org).name("Qualifications and certificates").sortOrder(order++).build());
        templateItemRepository.save(CareerOnboardingTemplateItem.builder().category(cat3).organization(org).title("Verify academic certificates").required(true).sortOrder(1).build());
        templateItemRepository.save(CareerOnboardingTemplateItem.builder().category(cat3).organization(org).title("Verify professional certificates/licences (if applicable)").required(false).sortOrder(2).build());
        var cat4 = templateCategoryRepository.save(CareerOnboardingTemplateCategory.builder().templateVersion(v).organization(org).name("Previous employment and professional records").sortOrder(order++).build());
        templateItemRepository.save(CareerOnboardingTemplateItem.builder().category(cat4).organization(org).title("Review previous employment references/records").required(false).sortOrder(1).build());
        var cat5 = templateCategoryRepository.save(CareerOnboardingTemplateCategory.builder().templateVersion(v).organization(org).name("Employment documentation").sortOrder(order++).build());
        templateItemRepository.save(CareerOnboardingTemplateItem.builder().category(cat5).organization(org).title("Review and collect required signed employment documents").required(true).sortOrder(1).build());
        var cat6 = templateCategoryRepository.save(CareerOnboardingTemplateCategory.builder().templateVersion(v).organization(org).name("Emergency contact and next-of-kin information").sortOrder(order++).build());
        templateItemRepository.save(CareerOnboardingTemplateItem.builder().category(cat6).organization(org).title("Collect emergency contact details").required(true).sortOrder(1).build());
        templateItemRepository.save(CareerOnboardingTemplateItem.builder().category(cat6).organization(org).title("Collect next-of-kin details where required").required(false).sortOrder(2).build());
        var cat7 = templateCategoryRepository.save(CareerOnboardingTemplateCategory.builder().templateVersion(v).organization(org).name("School-specific requirements").sortOrder(order++).build());
        templateItemRepository.save(CareerOnboardingTemplateItem.builder().category(cat7).organization(org).title("Complete school-specific onboarding requirements").required(false).sortOrder(1).build());
        var cat8 = templateCategoryRepository.save(CareerOnboardingTemplateCategory.builder().templateVersion(v).organization(org).name("Final approval").sortOrder(99).build());
        templateItemRepository.save(CareerOnboardingTemplateItem.builder().category(cat8).organization(org).title("Review outstanding requirements and approve onboarding").required(true).sortOrder(1).build());
        return t;
    }

    private CareerOnboardingTemplateVersion latestPublishedVersion(UUID templateId) {
        List<CareerOnboardingTemplateVersion> versions = templateVersionRepository.findByTemplateIdOrderByVersionNumberDesc(templateId);
        for (CareerOnboardingTemplateVersion v : versions) {
            if ("PUBLISHED".equals(v.getStatus())) return v;
        }
        return versions.isEmpty() ? null : versions.get(0);
    }

    private CareerOnboardingTemplateVersion requireLatestDraftVersion(CareerOnboardingTemplate t) {
        List<CareerOnboardingTemplateVersion> versions = templateVersionRepository.findByTemplateIdOrderByVersionNumberDesc(t.getId());
        if (versions.isEmpty() || !"DRAFT".equals(versions.get(0).getStatus())) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "A draft version is required to modify template structure");
        }
        return versions.get(0);
    }

    private void snapshotFromTemplate(CareerOnboardingHandoff handoff, CareerOnboardingTemplateVersion version) {
        List<CareerOnboardingTemplateCategory> cats = templateCategoryRepository.findByTemplateVersionIdOrderBySortOrderAsc(version.getId());
        for (CareerOnboardingTemplateCategory tc : cats) {
            CareerOnboardingHandoffCategory hc = CareerOnboardingHandoffCategory.builder()
                    .handoff(handoff)
                    .organization(handoff.getOrganization())
                    .templateCategoryId(tc.getId())
                    .name(tc.getName())
                    .sortOrder(tc.getSortOrder())
                    .build();
            hc = handoffCategoryRepository.save(hc);
            List<CareerOnboardingTemplateItem> items = templateItemRepository.findByCategoryIdOrderBySortOrderAsc(tc.getId());
            for (CareerOnboardingTemplateItem ti : items) {
                if (Boolean.TRUE.equals(ti.getArchived())) continue;
                handoffItemRepository.save(CareerOnboardingHandoffItem.builder()
                        .handoff(handoff)
                        .category(hc)
                        .organization(handoff.getOrganization())
                        .templateItemId(ti.getId())
                        .title(ti.getTitle())
                        .description(ti.getDescription())
                        .required(Boolean.TRUE.equals(ti.getRequired()))
                        .sortOrder(ti.getSortOrder())
                        .status(OnboardingItemStatus.PENDING)
                        .build());
            }
        }
    }

    @Transactional(readOnly = true)
    public List<CareerOnboardingHandoff> listHandoffs() {
        requireHasPerm(PERM_VIEW);
        UUID orgId = requireOrg();
        UUID branchId = BranchContext.getBranchId();
        if (branchId != null) {
            return handoffRepository.findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId);
        }
        requireAllCampusesAccess();
        return handoffRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId);
    }

    @Transactional(readOnly = true)
    public List<TemplateResponse> listTemplates() {
        requireHasPerm(PERM_VIEW);
        UUID orgId = requireOrg();
        return templateRepository.findByOrganizationIdOrderByNameAsc(orgId).stream()
                .map(t -> new TemplateResponse(
                        t.getId(),
                        t.getOrganization().getId(),
                        t.getName(),
                        Boolean.TRUE.equals(t.getArchived()),
                        t.getCreatedAt(),
                        t.getUpdatedAt()
                ))
                .toList();
    }

    private CareerOnboardingTemplate getTemplateEntity(UUID templateId) {
        requireHasPerm(PERM_VIEW);
        UUID orgId = requireOrg();
        return templateRepository.findById(templateId)
                .filter(x -> x.getOrganization().getId().equals(orgId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Template not found"));
    }

    @Transactional(readOnly = true)
    public TemplateResponse getTemplate(UUID templateId) {
        CareerOnboardingTemplate t = getTemplateEntity(templateId);
        return new TemplateResponse(
                t.getId(),
                t.getOrganization().getId(),
                t.getName(),
                Boolean.TRUE.equals(t.getArchived()),
                t.getCreatedAt(),
                t.getUpdatedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<TemplateVersionSummaryResponse> listTemplateVersions(UUID templateId) {
        requireHasPerm(PERM_VIEW);
        CareerOnboardingTemplate t = getTemplateEntity(templateId);
        return templateVersionRepository.findByTemplateIdOrderByVersionNumberDesc(t.getId()).stream()
                .map(v -> new TemplateVersionSummaryResponse(
                        v.getId(),
                        v.getVersionNumber(),
                        v.getStatus(),
                        v.getCreatedAt(),
                        v.getPublishedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public TemplateVersionDetailResponse getTemplateVersionDetail(UUID templateId, UUID versionId) {
        requireHasPerm(PERM_VIEW);
        CareerOnboardingTemplate t = getTemplateEntity(templateId);
        CareerOnboardingTemplateVersion v = templateVersionRepository.findById(versionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Template version not found"));
        if (!v.getTemplate().getId().equals(t.getId())
                || !v.getOrganization().getId().equals(t.getOrganization().getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Template version not found");
        }
        var versionDto = new TemplateVersionSummaryResponse(
                v.getId(),
                v.getVersionNumber(),
                v.getStatus(),
                v.getCreatedAt(),
                v.getPublishedAt()
        );
        List<CareerOnboardingTemplateCategory> cats = templateCategoryRepository
                .findByTemplateVersionIdOrderBySortOrderAsc(v.getId());
        List<TemplateCategoryWithItemsResponse> categories = new ArrayList<>();
        for (CareerOnboardingTemplateCategory c : cats) {
            List<CareerOnboardingTemplateItem> items = templateItemRepository
                    .findByCategoryIdOrderBySortOrderAsc(c.getId());
            var catDto = new TemplateCategoryResponse(c.getId(), c.getName(), c.getSortOrder());
            var itemDtos = items.stream()
                    .map(it -> new TemplateItemResponse(
                            it.getId(),
                            it.getTitle(),
                            it.getDescription(),
                            Boolean.TRUE.equals(it.getRequired()),
                            it.getSortOrder(),
                            Boolean.TRUE.equals(it.getArchived())
                    ))
                    .toList();
            categories.add(new TemplateCategoryWithItemsResponse(catDto, itemDtos));
        }
        return new TemplateVersionDetailResponse(versionDto, categories);
    }

    @Transactional(readOnly = true)
    public CareerOnboardingHandoff getHandoff(UUID handoffId) {
        requireHasPerm(PERM_VIEW);
        UUID orgId = requireOrg();
        CareerOnboardingHandoff h = handoffRepository.findByIdAndOrganizationId(handoffId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Handoff not found"));
        enforceRecordAccess(h.getBranch() != null ? h.getBranch().getId() : null);
        return h;
    }

    @Transactional(readOnly = true)
    public List<CareerOnboardingEvidence> listEvidence(UUID handoffId) {
        requireHasPerm(PERM_VIEW);
        getHandoff(handoffId); // access check
        return evidenceRepository.findByHandoffIdOrderByUploadedAtDesc(handoffId);
    }

    @Transactional(readOnly = true)
    public List<com.empuci.school_mgt_system.modules.audit.entity.AuditLog> listHistory(UUID handoffId) {
        requireHasPerm(PERM_VIEW);
        CareerOnboardingHandoff h = getHandoff(handoffId);
        return auditLogRepository.findByOrganizationIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(
                h.getOrganization().getId(), "CAREER_ONBOARDING_HANDOFF", handoffId);
    }

    @Transactional
    public CareerOnboardingEvidence uploadEvidence(UUID handoffId, UUID itemId, MultipartFile file) {
        requireHasPerm(PERM_MANAGE);
        CareerOnboardingHandoff h = getHandoffForUpdate(handoffId);
        if (h.getStatus() == OnboardingHandoffStatus.APPROVED || h.getStatus() == OnboardingHandoffStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Handoff is not editable");
        }
        CareerOnboardingHandoffItem item = null;
        if (itemId != null) {
            item = handoffItemRepository.findByIdAndOrganizationId(itemId, h.getOrganization().getId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Item not found"));
            if (!item.getHandoff().getId().equals(h.getId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Item does not belong to handoff");
        }
        if (file == null || file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is required");
        if (file.getSize() > 10L * 1024 * 1024) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File is too large (max 10MB)");
        String declared = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!CareerApplicationService.ALLOWED_CONTENT_TYPES.contains(declared)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported file type");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read uploaded file");
        }
        String detected = CareerApplicationService.detectContentTypePublic(bytes, file.getOriginalFilename());
        if (detected == null || !detected.equals(declared)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File content does not match the declared file type");
        }
        virusScanner.assertClean(bytes);
        String safeName = file.getOriginalFilename() == null || file.getOriginalFilename().isBlank() ? "document" : file.getOriginalFilename().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        if (safeName.length() > 255) safeName = safeName.substring(0, 255);
        String key = "careers/onboarding/" + h.getOrganization().getId() + "/" + h.getId() + "/" + UUID.randomUUID();
        assetStorage.store(key, bytes);
        User actor = currentUserOrNull();
        CareerOnboardingEvidence ev = CareerOnboardingEvidence.builder()
                .organization(h.getOrganization())
                .handoff(h)
                .handoffItem(item)
                .storageKey(key)
                .originalFileName(safeName)
                .contentType(detected)
                .fileSizeBytes((long) bytes.length)
                .uploadedByUser(actor)
                .build();
        ev = evidenceRepository.save(ev);
        try { auditService.record(actor, "CAREER_ONBOARDING_EVIDENCE_UPLOADED", "CAREER_ONBOARDING_HANDOFF", h.getId(), "evidence_id=" + ev.getId()); }
        catch (Exception e) { log.warn("audit failed: {}", e.getMessage()); }
        return ev;
    }

    @Transactional
    public TemplateResponse createTemplate(com.empuci.school_mgt_system.modules.careers.onboarding.dto.TemplateRequest req) {
        requireHasPerm(PERM_TEMPLATE_MANAGE);
        UUID orgId = requireOrg();
        var org = new com.empuci.school_mgt_system.modules.organization.entity.Organization();
        org.setId(orgId);
        String name = req == null || req.name() == null || req.name().isBlank() ? "New Onboarding Template" : req.name().trim();
        CareerOnboardingTemplate t = CareerOnboardingTemplate.builder().organization(org).name(name).archived(false).build();
        t = templateRepository.save(t);
        CareerOnboardingTemplateVersion v = CareerOnboardingTemplateVersion.builder()
                .template(t).organization(org).versionNumber(1).status("DRAFT").build();
        templateVersionRepository.save(v);
        return new TemplateResponse(t.getId(), orgId, t.getName(), Boolean.TRUE.equals(t.getArchived()), t.getCreatedAt(), t.getUpdatedAt());
    }

    @Transactional
    public TemplateResponse updateTemplate(UUID templateId, com.empuci.school_mgt_system.modules.careers.onboarding.dto.TemplateRequest req) {
        requireHasPerm(PERM_TEMPLATE_MANAGE);
        // load entity for update
        UUID orgId = requireOrg();
        CareerOnboardingTemplate t = templateRepository.findById(templateId)
                .filter(x -> x.getOrganization().getId().equals(orgId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Template not found"));
        if (req != null && req.name() != null && !req.name().isBlank()) t.setName(req.name().trim());
        if (req != null && req.archived() != null) t.setArchived(req.archived());
        t = templateRepository.save(t);
        return new TemplateResponse(t.getId(), orgId, t.getName(), Boolean.TRUE.equals(t.getArchived()), t.getCreatedAt(), t.getUpdatedAt());
    }

    @Transactional
    public TemplateCategoryResponse addCategory(UUID templateId, String name, Integer sortOrder) {
        requireHasPerm(PERM_TEMPLATE_MANAGE);
        CareerOnboardingTemplate t = getTemplateEntity(templateId);
        CareerOnboardingTemplateVersion draft = requireLatestDraftVersion(t);
        var org = new com.empuci.school_mgt_system.modules.organization.entity.Organization();
        org.setId(t.getOrganization().getId());
        String n = name == null || name.isBlank() ? "Category" : name.trim();
        int so = sortOrder == null ? 0 : sortOrder;
        var saved = templateCategoryRepository.save(com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingTemplateCategory.builder()
                .templateVersion(draft).organization(org).name(n).sortOrder(so).build());
        return new TemplateCategoryResponse(saved.getId(), saved.getName(), saved.getSortOrder());
    }

    @Transactional
    public TemplateCategoryResponse updateCategory(UUID templateId, UUID categoryId, com.empuci.school_mgt_system.modules.careers.onboarding.dto.CategoryRequest req) {
        requireHasPerm(PERM_TEMPLATE_MANAGE);
        CareerOnboardingTemplate t = getTemplateEntity(templateId);
        CareerOnboardingTemplateVersion draft = requireLatestDraftVersion(t);
        var cat = templateCategoryRepository.findById(categoryId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Category not found"));
        if (!cat.getTemplateVersion().getId().equals(draft.getId()) || !cat.getOrganization().getId().equals(t.getOrganization().getId())) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Category does not belong to draft template");
        }
        if (req != null && req.name() != null && !req.name().isBlank()) cat.setName(req.name().trim());
        if (req != null && req.sortOrder() != null) cat.setSortOrder(req.sortOrder());
        var saved = templateCategoryRepository.save(cat);
        return new TemplateCategoryResponse(saved.getId(), saved.getName(), saved.getSortOrder());
    }

    @Transactional
    public void deleteCategory(UUID templateId, UUID categoryId) {
        requireHasPerm(PERM_TEMPLATE_MANAGE);
        CareerOnboardingTemplate t = getTemplateEntity(templateId);
        CareerOnboardingTemplateVersion draft = requireLatestDraftVersion(t);
        var cat = templateCategoryRepository.findById(categoryId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Category not found"));
        if (!cat.getTemplateVersion().getId().equals(draft.getId()) || !cat.getOrganization().getId().equals(t.getOrganization().getId())) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Category does not belong to draft template");
        }
        var items = templateItemRepository.findByCategoryIdOrderBySortOrderAsc(categoryId);
        templateItemRepository.deleteAll(items);
        templateCategoryRepository.delete(cat);
    }

    @Transactional
    public TemplateItemResponse addItem(UUID templateId, UUID categoryId, com.empuci.school_mgt_system.modules.careers.onboarding.dto.ItemRequest req) {
        requireHasPerm(PERM_TEMPLATE_MANAGE);
        CareerOnboardingTemplate t = getTemplateEntity(templateId);
        CareerOnboardingTemplateVersion draft = requireLatestDraftVersion(t);
        var cat = templateCategoryRepository.findById(categoryId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Category not found"));
        if (!cat.getTemplateVersion().getId().equals(draft.getId()) || !cat.getOrganization().getId().equals(t.getOrganization().getId())) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Category does not belong to draft template");
        }
        var org = new com.empuci.school_mgt_system.modules.organization.entity.Organization();
        org.setId(t.getOrganization().getId());
        String title = req == null || req.title() == null || req.title().isBlank() ? "Item" : req.title().trim();
        var saved = templateItemRepository.save(com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingTemplateItem.builder()
                .category(cat).organization(org).title(title)
                .description(req != null ? req.description() : null)
                .required(req != null && req.required() != null ? req.required() : Boolean.TRUE)
                .sortOrder(req != null && req.sortOrder() != null ? req.sortOrder() : 0)
                .archived(req != null && req.archived() != null ? req.archived() : Boolean.FALSE)
                .build());
        return new TemplateItemResponse(saved.getId(), saved.getTitle(), saved.getDescription(), Boolean.TRUE.equals(saved.getRequired()), saved.getSortOrder(), Boolean.TRUE.equals(saved.getArchived()));
    }

    @Transactional
    public TemplateItemResponse updateItem(UUID templateId, UUID itemId, com.empuci.school_mgt_system.modules.careers.onboarding.dto.ItemRequest req) {
        requireHasPerm(PERM_TEMPLATE_MANAGE);
        CareerOnboardingTemplate t = getTemplateEntity(templateId);
        CareerOnboardingTemplateVersion draft = requireLatestDraftVersion(t);
        var item = templateItemRepository.findById(itemId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Item not found"));
        if (!item.getOrganization().getId().equals(t.getOrganization().getId()) || !item.getCategory().getTemplateVersion().getId().equals(draft.getId())) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Item does not belong to draft template");
        }
        if (req != null) {
            if (req.title() != null && !req.title().isBlank()) item.setTitle(req.title().trim());
            if (req.description() != null) item.setDescription(req.description());
            if (req.required() != null) item.setRequired(req.required());
            if (req.sortOrder() != null) item.setSortOrder(req.sortOrder());
            if (req.archived() != null) item.setArchived(req.archived());
        }
        var saved = templateItemRepository.save(item);
        return new TemplateItemResponse(saved.getId(), saved.getTitle(), saved.getDescription(), Boolean.TRUE.equals(saved.getRequired()), saved.getSortOrder(), Boolean.TRUE.equals(saved.getArchived()));
    }

    @Transactional
    public void reorderCategories(UUID templateId, java.util.List<UUID> orderedIds) {
        requireHasPerm(PERM_TEMPLATE_MANAGE);
        CareerOnboardingTemplate t = getTemplateEntity(templateId);
        CareerOnboardingTemplateVersion draft = requireLatestDraftVersion(t);
        if (orderedIds == null) return;
        int i = 0;
        for (UUID cid : orderedIds) {
            var cat = templateCategoryRepository.findById(cid).orElse(null);
            if (cat == null || !cat.getTemplateVersion().getId().equals(draft.getId())) continue;
            cat.setSortOrder(i++);
            templateCategoryRepository.save(cat);
        }
    }

    @Transactional
    public void reorderItems(UUID templateId, UUID categoryId, java.util.List<UUID> orderedIds) {
        requireHasPerm(PERM_TEMPLATE_MANAGE);
        CareerOnboardingTemplate t = getTemplateEntity(templateId);
        CareerOnboardingTemplateVersion draft = requireLatestDraftVersion(t);
        var cat = templateCategoryRepository.findById(categoryId)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Category not found"));
        if (!cat.getTemplateVersion().getId().equals(draft.getId())) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Category not in draft");
        }
        if (orderedIds == null) return;
        int i = 0;
        for (UUID iid : orderedIds) {
            var item = templateItemRepository.findById(iid).orElse(null);
            if (item == null || !item.getCategory().getId().equals(categoryId)) continue;
            item.setSortOrder(i++);
            templateItemRepository.save(item);
        }
    }

    @Transactional
    public CareerOnboardingHandoffItem setItemStatus(UUID handoffId, UUID itemId, OnboardingItemStatus status) {
        requireHasPerm(PERM_MANAGE);
        CareerOnboardingHandoff h = getHandoffForUpdate(handoffId);
        CareerOnboardingHandoffItem item = handoffItemRepository.findByIdAndOrganizationId(itemId, h.getOrganization().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Item not found"));
        if (!item.getHandoff().getId().equals(h.getId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Item does not belong to handoff");
        if (h.getStatus() == OnboardingHandoffStatus.APPROVED || h.getStatus() == OnboardingHandoffStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Handoff is not editable");
        }
        User actor = currentUserOrNull();
        item.setStatus(status);
        if (status == OnboardingItemStatus.COMPLETED) {
            item.setCompletedAt(Instant.now());
            item.setCompletedByUser(actor);
            item.setWaivedAt(null); item.setWaivedByUser(null); item.setWaiveReason(null);
        } else if (status == OnboardingItemStatus.WAIVED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use waive endpoint for mandatory waivers");
        } else {
            item.setCompletedAt(null); item.setCompletedByUser(null);
        }
        item = handoffItemRepository.save(item);
        recomputeHandoffStatus(h);
        try { auditService.record(actor, "CAREER_ONBOARDING_ITEM_UPDATED", "CAREER_ONBOARDING_HANDOFF", h.getId(), "item_id=" + itemId + " status=" + status); }
        catch (Exception e) { log.warn("audit failed: {}", e.getMessage()); }
        return item;
    }

    @Transactional
    public CareerOnboardingHandoffItem waiveItem(UUID handoffId, UUID itemId, String reason) {
        requireHasPerm(PERM_APPROVE);
        if (reason == null || reason.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Waiver reason is required");
        CareerOnboardingHandoff h = getHandoffForUpdate(handoffId);
        if (h.getStatus() == OnboardingHandoffStatus.APPROVED || h.getStatus() == OnboardingHandoffStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Handoff is not editable");
        }
        CareerOnboardingHandoffItem item = handoffItemRepository.findByIdAndOrganizationId(itemId, h.getOrganization().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Item not found"));
        if (!item.getHandoff().getId().equals(h.getId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Item does not belong to handoff");
        User actor = currentUserOrNull();
        item.setStatus(OnboardingItemStatus.WAIVED);
        item.setWaivedAt(Instant.now());
        item.setWaivedByUser(actor);
        item.setWaiveReason(reason.trim());
        item.setCompletedAt(null); item.setCompletedByUser(null);
        item = handoffItemRepository.save(item);
        recomputeHandoffStatus(h);
        try { auditService.record(actor, "CAREER_ONBOARDING_ITEM_WAIVED", "CAREER_ONBOARDING_HANDOFF", h.getId(), "item_id=" + itemId); }
        catch (Exception e) { log.warn("audit failed: {}", e.getMessage()); }
        return item;
    }

    @Transactional
    public CareerOnboardingHandoff cancel(UUID handoffId, String reason) {
        requireHasPerm(PERM_MANAGE);
        if (reason == null || reason.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cancellation reason is required");
        CareerOnboardingHandoff h = getHandoffForUpdate(handoffId);
        if (h.getStatus() == OnboardingHandoffStatus.APPROVED) throw new ResponseStatusException(HttpStatus.CONFLICT, "Approved handoff cannot be cancelled");
        if (h.getStatus() == OnboardingHandoffStatus.CANCELLED) return h;
        User actor = currentUserOrNull();
        h.setStatus(OnboardingHandoffStatus.CANCELLED);
        h.setCancelledAt(Instant.now());
        h.setCancelledByUser(actor);
        h.setCancelledReason(reason.trim());
        h = handoffRepository.save(h);
        try { auditService.record(actor, "CAREER_ONBOARDING_CANCELLED", "CAREER_ONBOARDING_HANDOFF", h.getId(), reason.trim()); }
        catch (Exception e) { log.warn("audit failed: {}", e.getMessage()); }
        return h;
    }

    @Transactional
    public CareerOnboardingHandoff approve(UUID handoffId, String notes) {
        requireHasPerm(PERM_APPROVE);
        CareerOnboardingHandoff h = getHandoffForUpdate(handoffId);
        if (h.getStatus() == OnboardingHandoffStatus.APPROVED) return h;
        if (h.getStatus() == OnboardingHandoffStatus.CANCELLED) throw new ResponseStatusException(HttpStatus.CONFLICT, "Cancelled handoff cannot be approved");
        List<CareerOnboardingHandoffItem> items = handoffItemRepository.findByHandoffIdOrderByCategoryIdAscSortOrderAsc(h.getId());
        for (CareerOnboardingHandoffItem it : items) {
            if (Boolean.TRUE.equals(it.getRequired())) {
                if (it.getStatus() != OnboardingItemStatus.COMPLETED && it.getStatus() != OnboardingItemStatus.WAIVED) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "All mandatory items must be completed or waived before approval.");
                }
            }
        }
        User actor = currentUserOrNull();
        h.setStatus(OnboardingHandoffStatus.APPROVED);
        h.setApprovedAt(Instant.now());
        h.setApprovedByUser(actor);
        h.setApprovalNotes(notes != null && !notes.isBlank() ? notes.trim() : null);
        h = handoffRepository.save(h);
        try { auditService.record(actor, "CAREER_ONBOARDING_APPROVED", "CAREER_ONBOARDING_HANDOFF", h.getId(), h.getApprovalNotes()); }
        catch (Exception e) { log.warn("audit failed: {}", e.getMessage()); }
        return h;
    }

    private void recomputeHandoffStatus(CareerOnboardingHandoff h) {
        if (h.getStatus() == OnboardingHandoffStatus.APPROVED || h.getStatus() == OnboardingHandoffStatus.CANCELLED) return;
        List<CareerOnboardingHandoffItem> items = handoffItemRepository.findByHandoffIdOrderByCategoryIdAscSortOrderAsc(h.getId());
        boolean anyWork = items.stream().anyMatch(i -> i.getStatus() != OnboardingItemStatus.PENDING);
        boolean allDone = items.stream().filter(i -> Boolean.TRUE.equals(i.getRequired()))
                .allMatch(i -> i.getStatus() == OnboardingItemStatus.COMPLETED || i.getStatus() == OnboardingItemStatus.WAIVED);
        if (allDone && !items.isEmpty()) h.setStatus(OnboardingHandoffStatus.READY_FOR_APPROVAL);
        else if (anyWork) h.setStatus(OnboardingHandoffStatus.IN_PROGRESS);
        else h.setStatus(OnboardingHandoffStatus.PENDING);
        handoffRepository.save(h);
    }

    private CareerOnboardingHandoff getHandoffForUpdate(UUID handoffId) {
        requireHasPerm(PERM_MANAGE);
        UUID orgId = requireOrg();
        CareerOnboardingHandoff h = handoffRepository.findByIdAndOrganizationId(handoffId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Handoff not found"));
        enforceRecordAccess(h.getBranch() != null ? h.getBranch().getId() : null);
        return h;
    }

    private void requireHasPerm(String perm) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        UUID orgId = requireOrg();
        boolean ok = authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), perm);
        if (!ok) ok = authorizationService.hasPermission(userId, orgId, null, perm);
        if (!ok) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Missing permission: " + perm);
    }

    private void enforceRecordAccess(UUID recordBranchId) {
        UUID activeBranch = BranchContext.getBranchId();
        if (recordBranchId == null) {
            if (activeBranch != null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Branch-restricted users cannot access whole-school records");
            requireAllCampusesAccess();
            return;
        }
        if (activeBranch != null && !activeBranch.equals(recordBranchId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this branch record");
        }
        if (activeBranch == null) {
            requireAllCampusesAccess();
        }
    }

    private void requireAllCampusesAccess() {
        if (!RecruitmentScopeContext.isAllCampuses()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "All Campuses scope required");
        }
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = requireOrg();
        boolean allowed = authorizationService.hasPermission(
                userId, orgId, BranchContext.getBranchId(), SCHOOL_WIDE_RECRUITMENT_PERMISSION);
        if (!allowed) {
            allowed = authorizationService.hasPermission(userId, orgId, null, SCHOOL_WIDE_RECRUITMENT_PERMISSION);
        }
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "School-wide recruitment permission required");
        }
    }

    private UUID requireOrg() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Organization context required");
        return orgId;
    }

    @Transactional
    public TemplateVersionSummaryResponse createDraftFromLatestPublished(UUID templateId) {
        requireHasPerm(PERM_TEMPLATE_MANAGE);
        CareerOnboardingTemplate t = getTemplateEntity(templateId);
        List<CareerOnboardingTemplateVersion> versions = templateVersionRepository.findByTemplateIdOrderByVersionNumberDesc(t.getId());
        if (!versions.isEmpty() && "DRAFT".equals(versions.get(0).getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A draft version already exists");
        }
        CareerOnboardingTemplateVersion source = null;
        for (CareerOnboardingTemplateVersion v : versions) {
            if ("PUBLISHED".equals(v.getStatus())) { source = v; break; }
        }
        if (source == null && !versions.isEmpty()) source = versions.get(0);
        if (source == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "No versions to copy from");
        int nextNum = versions.stream().mapToInt(CareerOnboardingTemplateVersion::getVersionNumber).max().orElse(0) + 1;
        var org = new com.empuci.school_mgt_system.modules.organization.entity.Organization();
        org.setId(t.getOrganization().getId());
        CareerOnboardingTemplateVersion draft = CareerOnboardingTemplateVersion.builder()
                .template(t).organization(org).versionNumber(nextNum).status("DRAFT").build();
        draft = templateVersionRepository.save(draft);
        // clone categories/items
        List<CareerOnboardingTemplateCategory> cats = templateCategoryRepository.findByTemplateVersionIdOrderBySortOrderAsc(source.getId());
        for (CareerOnboardingTemplateCategory sc : cats) {
            CareerOnboardingTemplateCategory dc = templateCategoryRepository.save(CareerOnboardingTemplateCategory.builder()
                    .templateVersion(draft).organization(org).name(sc.getName()).sortOrder(sc.getSortOrder()).build());
            List<CareerOnboardingTemplateItem> items = templateItemRepository.findByCategoryIdOrderBySortOrderAsc(sc.getId());
            for (CareerOnboardingTemplateItem si : items) {
                templateItemRepository.save(CareerOnboardingTemplateItem.builder()
                        .category(dc).organization(org).title(si.getTitle()).description(si.getDescription())
                        .required(Boolean.TRUE.equals(si.getRequired())).sortOrder(si.getSortOrder()).archived(Boolean.TRUE.equals(si.getArchived()))
                        .build());
            }
        }
        return new TemplateVersionSummaryResponse(draft.getId(), draft.getVersionNumber(), draft.getStatus(), draft.getCreatedAt(), draft.getPublishedAt());
    }

    @Transactional
    public TemplateVersionSummaryResponse publishLatestDraft(UUID templateId) {
        requireHasPerm(PERM_TEMPLATE_MANAGE);
        CareerOnboardingTemplate t = getTemplateEntity(templateId);
        List<CareerOnboardingTemplateVersion> versions = templateVersionRepository.findByTemplateIdOrderByVersionNumberDesc(t.getId());
        if (versions.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No template versions found");
        }
        CareerOnboardingTemplateVersion latest = versions.get(0);
        if (!"DRAFT".equals(latest.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Latest version is not a draft. Create a draft from published first.");
        }
        latest.setStatus("PUBLISHED");
        latest.setPublishedAt(java.time.Instant.now());
        latest = templateVersionRepository.save(latest);
        return new TemplateVersionSummaryResponse(latest.getId(), latest.getVersionNumber(), latest.getStatus(), latest.getCreatedAt(), latest.getPublishedAt());
    }

    @Transactional(readOnly = true)
    public CareerOnboardingEvidence getEvidence(UUID handoffId, UUID evidenceId) {
        requireHasPerm(PERM_VIEW);
        CareerOnboardingHandoff h = getHandoff(handoffId);
        CareerOnboardingEvidence ev = evidenceRepository.findById(evidenceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Evidence not found"));
        if (!ev.getHandoff().getId().equals(h.getId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Evidence not found");
        return ev;
    }

    @Transactional
    public CareerOnboardingEvidence getEvidenceForUpdate(UUID handoffId, UUID evidenceId) {
        requireHasPerm(PERM_VIEW);
        CareerOnboardingHandoff h = getHandoff(handoffId);
        CareerOnboardingEvidence ev = evidenceRepository.findByIdForUpdate(evidenceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Evidence not found"));
        if (!ev.getHandoff().getId().equals(h.getId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Evidence not found");
        return ev;
    }

    @Transactional(readOnly = true)
    public byte[] readEvidenceBytes(CareerOnboardingEvidence ev) {
        if (ev.getStorageKey() == null || ev.getStorageKey().isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No stored file for this evidence");
        }
        try {
            return assetStorage.read(ev.getStorageKey());
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not available");
        }
    }

    @Transactional
    public CareerOnboardingEvidence verifyEvidence(UUID handoffId, UUID evidenceId, String note) {
        requireHasPerm(PERM_APPROVE);
        CareerOnboardingEvidence ev = getEvidenceForUpdate(handoffId, evidenceId);
        User actor = currentUserOrNull();
        ev.setVerifiedAt(java.time.Instant.now());
        ev.setVerifiedByUser(actor);
        ev.setVerificationNote(note != null && !note.isBlank() ? note.trim() : null);
        ev = evidenceRepository.save(ev);
        try { auditService.record(actor, "CAREER_ONBOARDING_EVIDENCE_VERIFIED", "CAREER_ONBOARDING_HANDOFF", handoffId, "evidence_id=" + evidenceId); }
        catch (Exception e) { log.warn("audit failed: {}", e.getMessage()); }
        return ev;
    }

    @Transactional
    public void deleteEvidence(UUID handoffId, UUID evidenceId) {
        requireHasPerm(PERM_MANAGE);
        CareerOnboardingEvidence ev = getEvidenceForUpdate(handoffId, evidenceId);
        if (ev.getVerifiedAt() != null) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Verified evidence cannot be deleted");
        }
        if (ev.getSupersededAt() != null) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Superseded evidence cannot be deleted");
        }
        String key = ev.getStorageKey();
        evidenceRepository.delete(ev);
        if (key != null && !key.isBlank()) {
            try { assetStorage.delete(key); } catch (Exception e) { log.warn("Failed to delete asset {}: {}", key, e.getMessage()); }
        }
        try { auditService.record(currentUserOrNull(), "CAREER_ONBOARDING_EVIDENCE_DELETED", "CAREER_ONBOARDING_HANDOFF", handoffId, "evidence_id=" + evidenceId); }
        catch (Exception e) { log.warn("audit failed: {}", e.getMessage()); }
    }

    @Transactional
    public CareerOnboardingEvidence replaceEvidence(UUID handoffId, UUID evidenceId, MultipartFile file, String reason) {
        requireHasPerm(PERM_MANAGE);
        CareerOnboardingEvidence oldEv = getEvidenceForUpdate(handoffId, evidenceId);
        if (oldEv.getVerifiedAt() != null) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Verified evidence cannot be replaced");
        }
        if (oldEv.getSupersededAt() != null) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "Evidence already superseded");
        }
        // upload new evidence (reuse logic)
        CareerOnboardingEvidence newEv = uploadEvidence(handoffId, oldEv.getHandoffItem() != null ? oldEv.getHandoffItem().getId() : null, file);
        User actor = currentUserOrNull();
        oldEv.setSupersededAt(java.time.Instant.now());
        oldEv.setSupersededByUser(actor);
        oldEv.setSupersededReason(reason != null && !reason.isBlank() ? reason.trim() : "Replaced");
        evidenceRepository.save(oldEv);
        try { auditService.record(actor, "CAREER_ONBOARDING_EVIDENCE_REPLACED", "CAREER_ONBOARDING_HANDOFF", handoffId, "old_evidence_id=" + evidenceId + ",new_evidence_id=" + newEv.getId()); }
        catch (Exception e) { log.warn("audit failed: {}", e.getMessage()); }
        return newEv;
    }

    private User currentUserOrNull() {
        UUID uid = securityContextHelper.getAuthenticatedUserId();
        if (uid == null) return null;
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) return null;
        return userRepository.findByIdAndOrganization_Id(uid, orgId).orElse(null);
    }
}
