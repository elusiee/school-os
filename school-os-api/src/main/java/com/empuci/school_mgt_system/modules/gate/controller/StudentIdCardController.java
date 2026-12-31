package com.empuci.school_mgt_system.modules.gate.controller;

import com.empuci.school_mgt_system.modules.gate.dto.request.StudentIdCardConfigRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.StudentIdCardScanRequest;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardConfigResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardIssueResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardScanResponse;
import com.empuci.school_mgt_system.modules.gate.dto.response.StudentIdCardStatusResponse;
import com.empuci.school_mgt_system.modules.gate.service.StudentIdCardService;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/gate/student-cards")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.STUDENT_ID_CARDS, displayName = "student ID cards")
public class StudentIdCardController {
    private final StudentIdCardService cards;

    @GetMapping("/settings")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_SETTINGS_VIEW')")
    public ResponseEntity<StudentIdCardConfigResponse> getConfig() {
        return ResponseEntity.ok(cards.getConfig());
    }

    @PutMapping("/settings")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<StudentIdCardConfigResponse> updateConfig(
            @Valid @RequestBody StudentIdCardConfigRequest request) {
        return ResponseEntity.ok(cards.updateConfig(request));
    }

    @PostMapping("/students/{studentId}/issue")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_UPDATE')")
    public ResponseEntity<StudentIdCardIssueResponse> issue(@PathVariable UUID studentId) {
        return ResponseEntity.ok(cards.issue(studentId));
    }

    @GetMapping("/students/{studentId}/view")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_UPDATE')")
    public ResponseEntity<StudentIdCardIssueResponse> viewActive(@PathVariable UUID studentId) {
        return ResponseEntity.ok(cards.viewActive(studentId));
    }

    @PostMapping("/students/{studentId}/revoke")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_UPDATE')")
    public ResponseEntity<Map<String, Boolean>> revoke(@PathVariable UUID studentId) {
        return ResponseEntity.ok(Map.of("revoked", cards.revoke(studentId)));
    }

    @GetMapping("/students/{studentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_VIEW')")
    public ResponseEntity<StudentIdCardStatusResponse> status(@PathVariable UUID studentId) {
        return ResponseEntity.ok(cards.status(studentId));
    }

    @GetMapping("/students/{studentId}/assets/{assetId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_VIEW')")
    public ResponseEntity<byte[]> signatoryAsset(@PathVariable UUID studentId, @PathVariable UUID assetId) {
        AssetService.AssetContent content = cards.signatoryAsset(studentId, assetId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"student-id-card-image\"")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300, must-revalidate")
                .eTag("\"" + content.sha256() + "\"")
                .body(content.bytes());
    }

    @PostMapping("/scan")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'GATE_ARRIVAL_RECORD') || @authorizationEvaluator.hasPermission(authentication, 'GATE_DEPARTURE_RECORD')")
    public ResponseEntity<StudentIdCardScanResponse> scan(@Valid @RequestBody StudentIdCardScanRequest request) {
        return ResponseEntity.ok(cards.scan(request.token()));
    }
}
