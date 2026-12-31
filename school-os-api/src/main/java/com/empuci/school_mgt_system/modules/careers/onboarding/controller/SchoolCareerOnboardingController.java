package com.empuci.school_mgt_system.modules.careers.onboarding.controller;

import com.empuci.school_mgt_system.modules.careers.onboarding.dto.CategoryRequest;
import com.empuci.school_mgt_system.modules.careers.onboarding.dto.ItemRequest;
import com.empuci.school_mgt_system.modules.careers.onboarding.dto.TemplateRequest;
import com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingHandoff;
import com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingHandoffItem;
import com.empuci.school_mgt_system.modules.careers.onboarding.entity.CareerOnboardingEvidence;
import com.empuci.school_mgt_system.modules.careers.onboarding.entity.OnboardingItemStatus;
import com.empuci.school_mgt_system.modules.careers.onboarding.repository.CareerOnboardingHandoffCategoryRepository;
import com.empuci.school_mgt_system.modules.careers.onboarding.repository.CareerOnboardingHandoffItemRepository;
import com.empuci.school_mgt_system.modules.careers.onboarding.service.CareerOnboardingService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/careers/onboarding")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.RECRUITMENT, displayName = "recruitment and careers")
public class SchoolCareerOnboardingController {

    private final CareerOnboardingService service;
    private final CareerOnboardingHandoffItemRepository itemRepo;
    private final CareerOnboardingHandoffCategoryRepository categoryRepo;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<CareerOnboardingHandoff>> list() {
        return ResponseEntity.ok(service.listHandoffs());
    }

    @GetMapping("/templates")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> listTemplates() {
        return ResponseEntity.ok(service.listTemplates());
    }

    @GetMapping("/templates/{templateId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> getTemplate(@PathVariable UUID templateId) {
        return ResponseEntity.ok(service.getTemplate(templateId));
    }

    @GetMapping("/templates/{templateId}/versions")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> listTemplateVersions(@PathVariable UUID templateId) {
        return ResponseEntity.ok(service.listTemplateVersions(templateId));
    }

    @GetMapping("/templates/{templateId}/versions/{versionId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> getTemplateVersionDetail(@PathVariable UUID templateId, @PathVariable UUID versionId) {
        return ResponseEntity.ok(service.getTemplateVersionDetail(templateId, versionId));
    }

    @PostMapping("/templates")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> createTemplate(@RequestBody(required = false) TemplateRequest req) {
        return ResponseEntity.ok(service.createTemplate(req));
    }

    @PutMapping("/templates/{templateId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> updateTemplate(@PathVariable UUID templateId, @RequestBody(required = false) TemplateRequest req) {
        return ResponseEntity.ok(service.updateTemplate(templateId, req));
    }

    @PostMapping("/templates/{templateId}/draft")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> createDraft(@PathVariable UUID templateId) {
        return ResponseEntity.ok(service.createDraftFromLatestPublished(templateId));
    }

    @PostMapping("/templates/{templateId}/publish")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> publishTemplate(@PathVariable UUID templateId) {
        return ResponseEntity.ok(service.publishLatestDraft(templateId));
    }

    @PostMapping("/templates/{templateId}/categories")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> addCategory(@PathVariable UUID templateId, @RequestBody(required = false) CategoryRequest req) {
        String name = req == null ? null : req.name();
        Integer sortOrder = req == null ? null : req.sortOrder();
        return ResponseEntity.ok(service.addCategory(templateId, name, sortOrder));
    }

    @PutMapping("/templates/{templateId}/categories/{categoryId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> updateCategory(@PathVariable UUID templateId, @PathVariable UUID categoryId, @RequestBody(required = false) CategoryRequest req) {
        return ResponseEntity.ok(service.updateCategory(templateId, categoryId, req));
    }

    @DeleteMapping("/templates/{templateId}/categories/{categoryId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> deleteCategory(@PathVariable UUID templateId, @PathVariable UUID categoryId) {
        service.deleteCategory(templateId, categoryId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/templates/{templateId}/categories/reorder")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> reorderCategories(@PathVariable UUID templateId, @RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        java.util.List<String> ids = (java.util.List<String>) body.get("orderedIds");
        java.util.List<UUID> uuids = ids == null ? java.util.List.of() : ids.stream().map(UUID::fromString).toList();
        service.reorderCategories(templateId, uuids);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/templates/{templateId}/categories/{categoryId}/items")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> addItem(@PathVariable UUID templateId, @PathVariable UUID categoryId, @RequestBody(required = false) ItemRequest req) {
        return ResponseEntity.ok(service.addItem(templateId, categoryId, req));
    }

    @PutMapping("/templates/{templateId}/categories/{categoryId}/items/reorder")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> reorderItems(@PathVariable UUID templateId, @PathVariable UUID categoryId, @RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        java.util.List<String> ids = (java.util.List<String>) body.get("orderedIds");
        java.util.List<UUID> uuids = ids == null ? java.util.List.of() : ids.stream().map(UUID::fromString).toList();
        service.reorderItems(templateId, categoryId, uuids);
        return ResponseEntity.ok().build();
    }

    @PutMapping("/templates/{templateId}/items/{itemId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> updateItem(@PathVariable UUID templateId, @PathVariable UUID itemId, @RequestBody(required = false) ItemRequest req) {
        return ResponseEntity.ok(service.updateItem(templateId, itemId, req));
    }

    @GetMapping("/{handoffId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> detail(@PathVariable UUID handoffId) {
        var h = service.getHandoff(handoffId);
        var items = itemRepo.findByHandoffIdOrderByCategoryIdAscSortOrderAsc(handoffId);
        var categories = categoryRepo.findByHandoffIdOrderBySortOrderAsc(handoffId);
        return ResponseEntity.ok(Map.of("handoff", h, "items", items, "categories", categories));
    }

    @GetMapping("/{handoffId}/evidence")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<CareerOnboardingEvidence>> listEvidence(@PathVariable UUID handoffId) {
        return ResponseEntity.ok(service.listEvidence(handoffId));
    }

    @GetMapping("/{handoffId}/history")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> listHistory(@PathVariable UUID handoffId) {
        return ResponseEntity.ok(service.listHistory(handoffId));
    }

    @PostMapping(value = "/{handoffId}/evidence", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<CareerOnboardingEvidence> uploadEvidence(@PathVariable UUID handoffId,
                                                                   @RequestParam(required = false) UUID itemId,
                                                                   @RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(service.uploadEvidence(handoffId, itemId, file));
    }

    @GetMapping("/{handoffId}/evidence/{evidenceId}/download")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> downloadEvidence(@PathVariable UUID handoffId, @PathVariable UUID evidenceId) {
        var ev = service.getEvidence(handoffId, evidenceId);
        byte[] bytes = service.readEvidenceBytes(ev);
        String ct = ev.getContentType() != null ? ev.getContentType() : "application/octet-stream";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + (ev.getOriginalFileName() != null ? ev.getOriginalFileName().replace("\"", "'") : "file") + "\"")
                .contentType(MediaType.parseMediaType(ct))
                .body(bytes);
    }

    @PostMapping("/{handoffId}/evidence/{evidenceId}/verify")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<CareerOnboardingEvidence> verifyEvidence(@PathVariable UUID handoffId, @PathVariable UUID evidenceId, @RequestBody(required = false) Map<String, String> body) {
        String note = body == null ? null : body.get("note");
        return ResponseEntity.ok(service.verifyEvidence(handoffId, evidenceId, note));
    }

    @PostMapping(value = "/{handoffId}/evidence/{evidenceId}/replace", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<CareerOnboardingEvidence> replaceEvidence(@PathVariable UUID handoffId, @PathVariable UUID evidenceId,
                                                                     @RequestPart("file") MultipartFile file,
                                                                     @RequestParam(required = false) String reason) {
        return ResponseEntity.ok(service.replaceEvidence(handoffId, evidenceId, file, reason));
    }

    @DeleteMapping("/{handoffId}/evidence/{evidenceId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> deleteEvidence(@PathVariable UUID handoffId, @PathVariable UUID evidenceId) {
        service.deleteEvidence(handoffId, evidenceId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{handoffId}/items/{itemId}/status")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<CareerOnboardingHandoffItem> setStatus(@PathVariable UUID handoffId, @PathVariable UUID itemId, @RequestBody Map<String, String> body) {
        OnboardingItemStatus st = OnboardingItemStatus.valueOf(body.getOrDefault("status", "PENDING"));
        return ResponseEntity.ok(service.setItemStatus(handoffId, itemId, st));
    }

    @PostMapping("/{handoffId}/items/{itemId}/waive")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<CareerOnboardingHandoffItem> waive(@PathVariable UUID handoffId, @PathVariable UUID itemId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(service.waiveItem(handoffId, itemId, body.get("reason")));
    }

    @PostMapping("/{handoffId}/cancel")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<CareerOnboardingHandoff> cancel(@PathVariable UUID handoffId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(service.cancel(handoffId, body.get("reason")));
    }

    @PostMapping("/{handoffId}/approve")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<CareerOnboardingHandoff> approve(@PathVariable UUID handoffId, @RequestBody(required = false) Map<String, String> body) {
        String notes = body == null ? null : body.get("notes");
        return ResponseEntity.ok(service.approve(handoffId, notes));
    }
}
