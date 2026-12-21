package com.empuci.school_mgt_system.modules.grading.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentConfigBulkLockRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentConfigUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.BulkLockResponse;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentAggregationPolicy;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentDeliveryMode;
import com.empuci.school_mgt_system.modules.grading.service.AssessmentConfigService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.UUID;

@RestController
@RequestMapping("/assessment-configs") // adjust if your other controllers use a different base path
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "grading", displayName = "grading")
public class AssessmentConfigController {

    private final AssessmentConfigService assessmentConfigService;
    private final SecurityContextHelper securityHelper;

    /**
     * Partial update: null fields mean "not changing".
     * Rejected by the service when the config is locked and a protected field differs.
     */
    @PatchMapping("/{configId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CONFIG_UPDATE')")
    public ResponseEntity<AssessmentConfigResponse> updateAssessmentConfig(
            @RequestHeader(name = "X-Active-Branch", required = false) UUID activeBranchId,
            @PathVariable UUID configId,
            @Valid @RequestBody AssessmentConfigUpdateRequest request
    ) {
        AssessmentConfig updated = assessmentConfigService.updateAssessmentConfig(activeBranchId, configId, request);
        return ResponseEntity.ok(AssessmentConfigResponse.from(updated));
    }

    /** Confirms the configuration. Its definition becomes read-only and it becomes eligible for score entry. */
    @PostMapping("/{configId}/lock")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CONFIG_LOCK')")
    public ResponseEntity<AssessmentConfigResponse> lockAssessmentConfig(
            @RequestHeader(name = "X-Active-Branch", required = false) UUID activeBranchId,
            @PathVariable UUID configId
    ) {
        UUID actingUserId = securityHelper.getAuthenticatedUserId();
        AssessmentConfig locked = assessmentConfigService.lockAssessmentConfig(activeBranchId, configId, actingUserId);
        return ResponseEntity.ok(AssessmentConfigResponse.from(locked));
    }

    /** Reopens the configuration for editing. Uses a separate, stronger permission than lock. */
    @PostMapping("/{configId}/unlock")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CONFIG_UNLOCK')")
    public ResponseEntity<AssessmentConfigResponse> unlockAssessmentConfig(
            @RequestHeader(name = "X-Active-Branch", required = false) UUID activeBranchId,
            @PathVariable UUID configId
    ) {
        UUID actingUserId = securityHelper.getAuthenticatedUserId();
        AssessmentConfig unlocked = assessmentConfigService.unlockAssessmentConfig(activeBranchId, configId, actingUserId);
        return ResponseEntity.ok(AssessmentConfigResponse.from(unlocked));
    }

    /** Flat response so the lazy entity graph never reaches Jackson. */
    public record AssessmentConfigResponse(
            UUID id,
            String name,
            BigDecimal weightPercentage,
            BigDecimal maxScore,
            Integer sequence,
            boolean isLocked,
            UUID termId,
            String termName,
            UUID subjectId,
            String subjectName,
            UUID classId,
            String className,
            UUID academicSessionId,
            AssessmentDeliveryMode deliveryMode,
            AssessmentAggregationPolicy aggregationPolicy
    ) {
        static AssessmentConfigResponse from(AssessmentConfig c) {
            return new AssessmentConfigResponse(
                    c.getId(),
                    c.getName(),
                    c.getWeightPercentage(),
                    c.getMaxScore(),
                    c.getSequence(),
                    Boolean.TRUE.equals(c.getIsLocked()),
                    c.getTerm() != null ? c.getTerm().getId() : null,
                    c.getTerm() != null ? c.getTerm().getName() : null,
                    c.getSubject() != null ? c.getSubject().getId() : null,
                    c.getSubject() != null ? c.getSubject().getName() : null,
                    c.getClasses() != null ? c.getClasses().getId() : null,
                    c.getClasses() != null ? c.getClasses().getName() : null,
                    c.getAcademicSession() != null ? c.getAcademicSession().getId() : null,
                    c.getDeliveryMode(),
                    c.getAggregationPolicy()
            );
        }
    }

    /** Locks one subject (subjectId set) or the whole class (subjectId null) for a class and term. */
    @PostMapping("/lock")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CONFIG_LOCK')")
    public ResponseEntity<BulkLockResponse> lockAssessmentConfigs(
            @RequestHeader(name = "X-Active-Branch", required = false) UUID activeBranchId,
            @Valid @RequestBody AssessmentConfigBulkLockRequest request
    ) {
        UUID actingUserId = securityHelper.getAuthenticatedUserId();
        return ResponseEntity.ok(assessmentConfigService.lockAssessmentConfigs(activeBranchId, request, actingUserId));
    }
}
